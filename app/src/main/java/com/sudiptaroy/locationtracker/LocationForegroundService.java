package com.sudiptaroy.locationtracker;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.location.LocationManagerCompat;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.sudiptaroy.locationtracker.db.AppDatabase;
import com.sudiptaroy.locationtracker.db.LocationEntity;
import com.sudiptaroy.locationtracker.util.PrefsHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Foreground service that keeps requesting location updates at a configurable
 * interval, persists each update to Room, and shows a Toast for every fetch.
 * Runs independently of the activity lifecycle - survives minimize / recent-apps removal.
 */
public class LocationForegroundService extends Service {

    private static final String TAG = "LocationFGService";
    private static final String CHANNEL_ID = "location_tracker_channel";
    private static final int NOTIFICATION_ID = 1001;

    // Two fixes arriving within this window are treated as the same event
    // (e.g. the "double fetch" that can happen right after an interval change).
    private static final long MIN_GAP_BETWEEN_INSERTS_MS = 3000;

    // How long location records are kept before automatic cleanup.
    private static final long RETENTION_MILLIS = TimeUnit.DAYS.toMillis(30);

    // Run the retention cleanup every N inserts rather than on every single one.
    private static final int CLEANUP_EVERY_N_INSERTS = 20;

    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private Handler mainHandler;
    private SharedPreferences prefs;
    private SharedPreferences.OnSharedPreferenceChangeListener prefsListener;
    private BroadcastReceiver locationSettingsReceiver;

    private long lastInsertTimestamp = 0L;
    private int insertCounter = 0;
    private boolean wasLocationEnabled = true;

    @Override
    public void onCreate() {
        super.onCreate();
        mainHandler = new Handler(Looper.getMainLooper());
        prefs = PrefsHelper.getPrefs(this);

        // startForeground() must be called within seconds of the service starting,
        // regardless of what happens next - so this comes before any check that
        // might bail out early.
        createNotificationChannel();
        startForeground(NOTIFICATION_ID, buildNotification("Location tracking started"));

        int playServicesStatus = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this);
        if (playServicesStatus != ConnectionResult.SUCCESS) {
            mainHandler.post(() -> Toast.makeText(getApplicationContext(),
                    "Google Play Services is required for location tracking", Toast.LENGTH_LONG).show());
            stopSelf();
            return;
        }

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        LocationManager systemLocationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        wasLocationEnabled = systemLocationManager != null
                && LocationManagerCompat.isLocationEnabled(systemLocationManager);

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult result) {
                try {
                    Location location = result.getLastLocation();
                    if (location != null) {
                        onNewLocation(location);
                    }
                } catch (Throwable t) {
                    // A single malformed fix should never crash the whole service.
                    Log.e(TAG, "Failed to process a location update", t);
                }
            }
        };

        startLocationUpdates();
        registerLocationSettingsReceiver();

        // If the user changes the interval from Settings while this service is running,
        // pick it up immediately instead of requiring a restart.
        prefsListener = (sharedPreferences, key) -> {
            if (PrefsHelper.KEY_INTERVAL_MINUTES.equals(key)) {
                restartLocationUpdates();
            }
        };
        prefs.registerOnSharedPreferenceChangeListener(prefsListener);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Ask the system to recreate this service with a null intent if it gets killed.
        return START_STICKY;
    }

    private void startLocationUpdates() {
        long intervalMillis = PrefsHelper.getIntervalMinutes(this) * 60 * 1000;

        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMillis)
                .setMinUpdateIntervalMillis(intervalMillis)
                .build();

        try {
            fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
        } catch (SecurityException e) {
            // Permission was revoked at runtime - nothing useful this service can do.
            stopSelf();
        }
    }

    private void restartLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback);
        startLocationUpdates();
    }

    private void onNewLocation(Location location) {
        long now = System.currentTimeMillis();

        // Discard fixes that are too old to be useful (a cached fix served immediately
        // on a fresh request, rather than a genuinely new reading).
        long fixAgeMs = (SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos()) / 1_000_000L;
        long currentIntervalMillis = PrefsHelper.getIntervalMinutes(this) * 60_000L;
        long maxAcceptableAgeMs = Math.max(currentIntervalMillis * 2, 60_000L);
        if (fixAgeMs > maxAcceptableAgeMs) {
            return;
        }

        // Collapse near-duplicate fixes (e.g. the immediate fix that can fire right
        // after removeLocationUpdates()/requestLocationUpdates() following a settings change).
        if (now - lastInsertTimestamp < MIN_GAP_BETWEEN_INSERTS_MS) {
            return;
        }
        lastInsertTimestamp = now;

        LocationEntity entity = new LocationEntity(location.getLatitude(), location.getLongitude(), now);

        AppDatabase.databaseWriteExecutor.execute(() -> {
            AppDatabase.getInstance(getApplicationContext()).locationDao().insert(entity);

            insertCounter++;
            if (insertCounter % CLEANUP_EVERY_N_INSERTS == 0) {
                long cutoff = System.currentTimeMillis() - RETENTION_MILLIS;
                AppDatabase.getInstance(getApplicationContext()).locationDao().deleteOlderThan(cutoff);
            }
        });

        String time = new SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(new Date(now));
        String message = "Location updated: " +
                String.format(Locale.US, "%.5f, %.5f", location.getLatitude(), location.getLongitude()) +
                " at " + time;

        mainHandler.post(() -> Toast.makeText(getApplicationContext(), message, Toast.LENGTH_SHORT).show());

        updateNotification("Last update: " + time);
    }

    /**
     * Detects the device's location setting being toggled off/on while tracking is
     * active, since FusedLocationProviderClient otherwise just stops delivering
     * results with no error or callback to react to.
     */
    private void registerLocationSettingsReceiver() {
        locationSettingsReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                boolean nowEnabled = lm != null && LocationManagerCompat.isLocationEnabled(lm);
                if (nowEnabled != wasLocationEnabled) {
                    wasLocationEnabled = nowEnabled;
                    String msg = nowEnabled
                            ? "Location turned back on - tracking resumed"
                            : "Device location is off - tracking paused until it's back on";
                    mainHandler.post(() -> Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_LONG).show());
                    updateNotification(nowEnabled ? "Tracking active" : "Waiting - device location is off");
                }
            }
        };

        IntentFilter filter = new IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(locationSettingsReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(locationSettingsReceiver, filter);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Location Tracking", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shows ongoing background location tracking status");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String text) {
        Intent openAppIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, openAppIntent, PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Location Tracker")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String text) {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification(text));
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (fusedLocationClient != null && locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
        if (prefs != null && prefsListener != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(prefsListener);
        }
        if (locationSettingsReceiver != null) {
            try {
                unregisterReceiver(locationSettingsReceiver);
            } catch (IllegalArgumentException ignored) {
                // Already unregistered - safe to ignore.
            }
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}