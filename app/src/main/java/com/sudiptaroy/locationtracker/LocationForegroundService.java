package com.sudiptaroy.locationtracker;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.Location;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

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

/**
 * Foreground service that keeps requesting location updates at a configurable
 * interval, persists each update to Room, and shows a Toast for every fetch.
 * Runs independently of the activity lifecycle - survives minimize / recent-apps removal.
 */
public class LocationForegroundService extends Service {

    private static final String CHANNEL_ID = "location_tracker_channel";
    private static final int NOTIFICATION_ID = 1001;

    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private Handler mainHandler;
    private SharedPreferences prefs;
    private SharedPreferences.OnSharedPreferenceChangeListener prefsListener;

    @Override
    public void onCreate() {
        super.onCreate();
        mainHandler = new Handler(Looper.getMainLooper());
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        prefs = PrefsHelper.getPrefs(this);

        createNotificationChannel();
        startForeground(NOTIFICATION_ID, buildNotification("Location tracking started"));

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult result) {
                Location location = result.getLastLocation();
                if (location != null) {
                    onNewLocation(location);
                }
            }
        };

        startLocationUpdates();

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
        // Ask the system to recreate this service with a null intent if it gets killed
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
        long timestamp = System.currentTimeMillis();
        LocationEntity entity = new LocationEntity(location.getLatitude(), location.getLongitude(), timestamp);

        AppDatabase.databaseWriteExecutor.execute(() ->
                AppDatabase.getInstance(getApplicationContext()).locationDao().insert(entity)
        );

        String time = new SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(new Date(timestamp));
        String message = "Location updated: " +
                String.format(Locale.US, "%.5f, %.5f", location.getLatitude(), location.getLongitude()) +
                " at " + time;

        mainHandler.post(() -> Toast.makeText(getApplicationContext(), message, Toast.LENGTH_SHORT).show());

        updateNotification("Last update: " + time);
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
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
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
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
