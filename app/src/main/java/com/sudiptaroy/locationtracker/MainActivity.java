package com.sudiptaroy.locationtracker;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sudiptaroy.locationtracker.adapter.LocationAdapter;
import com.sudiptaroy.locationtracker.db.AppDatabase;

import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    // Local, UI-only flag - separate from PrefsHelper, which is reserved for the
    // interval setting per the data layer's single responsibility.
    private static final String UI_PREFS_NAME = "ui_prefs";
    private static final String KEY_OEM_HINT_SHOWN = "oem_hint_shown";

    private LocationAdapter adapter;
    private View statusDot;

    // Step 3 (Android 10+ only): background location must be requested in its own dialog,
    // after foreground location has already been granted.
    private final ActivityResultLauncher<String> backgroundPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                requestIgnoreBatteryOptimizationsIfNeeded();
                startTrackingService();
            });

    // Step 1: fine + coarse location together.
    private final ActivityResultLauncher<String[]> foregroundPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean fineGranted = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION));
                if (!fineGranted) {
                    Toast.makeText(this, "Location permission is required to track location", Toast.LENGTH_LONG).show();
                    return;
                }
                requestBackgroundPermissionIfNeeded();
            });

    // Android 13+ requires explicit permission just to show the foreground service notification.
    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                // Optional - tracking still works without it, just less visible to the user.
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        RecyclerView recyclerView = findViewById(R.id.recyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new LocationAdapter();
        recyclerView.setAdapter(adapter);

        statusDot = findViewById(R.id.statusDot);
        TextView tvEmptyState = findViewById(R.id.tvEmptyState);

        AppDatabase.getInstance(this).locationDao().getAllLocations()
                .observe(this, locations -> {
                    adapter.submitList(locations);
                    tvEmptyState.setVisibility(locations.isEmpty() ? View.VISIBLE : View.GONE);
                });

        Button btnStart = findViewById(R.id.btnStart);
        Button btnStop = findViewById(R.id.btnStop);
        Button btnSettings = findViewById(R.id.btnSettings);

        btnStart.setOnClickListener(v -> onStartTapped());
        btnStop.setOnClickListener(v -> stopTrackingService());
        btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        requestNotificationPermissionIfNeeded();
    }

    private void onStartTapped() {
        if (isAggressiveBatteryOem() && !hasShownOemHint()) {
            markOemHintShown();
            new AlertDialog.Builder(this)
                    .setTitle("One extra step for your phone")
                    .setMessage("Your phone's manufacturer (" + Build.MANUFACTURER + ") may stop " +
                            "background apps automatically. For reliable tracking, please allow " +
                            "\"Autostart\" / disable battery restrictions for this app from your " +
                            "phone's Settings app.")
                    .setCancelable(false)
                    .setPositiveButton("Got it", (dialog, which) -> requestPermissionsAndStart())
                    .show();
        } else {
            requestPermissionsAndStart();
        }
    }

    private void requestPermissionsAndStart() {
        boolean fineGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;

        if (!fineGranted) {
            foregroundPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        } else {
            requestBackgroundPermissionIfNeeded();
        }
    }

    private void requestBackgroundPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            boolean backgroundGranted = ContextCompat.checkSelfPermission(
                    this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;
            if (!backgroundGranted) {
                backgroundPermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION);
                return;
            }
        }
        requestIgnoreBatteryOptimizationsIfNeeded();
        startTrackingService();
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    /**
     * Best-effort only: asks the user to exempt the app from standard Android Doze /
     * battery optimization. This does NOT cover OEM-specific systems like MIUI's
     * Autostart list - those have no public API and are handled by the hint dialog
     * in onStartTapped() instead.
     */
    private void requestIgnoreBatteryOptimizationsIfNeeded() {
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        String packageName = getPackageName();
        if (powerManager != null && !powerManager.isIgnoringBatteryOptimizations(packageName)) {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + packageName));
            try {
                startActivity(intent);
            } catch (ActivityNotFoundException e) {
                // Some OEMs block this intent entirely - nothing more to do from code.
            }
        }
    }

    private boolean isAggressiveBatteryOem() {
        String manufacturer = Build.MANUFACTURER.toLowerCase(Locale.ROOT);
        return manufacturer.contains("xiaomi") || manufacturer.contains("redmi")
                || manufacturer.contains("oppo") || manufacturer.contains("vivo")
                || manufacturer.contains("realme") || manufacturer.contains("oneplus");
    }

    private boolean hasShownOemHint() {
        return getSharedPreferences(UI_PREFS_NAME, MODE_PRIVATE).getBoolean(KEY_OEM_HINT_SHOWN, false);
    }

    private void markOemHintShown() {
        SharedPreferences.Editor editor = getSharedPreferences(UI_PREFS_NAME, MODE_PRIVATE).edit();
        editor.putBoolean(KEY_OEM_HINT_SHOWN, true).apply();
    }

    private void startTrackingService() {
        Intent serviceIntent = new Intent(this, LocationForegroundService.class);
        ContextCompat.startForegroundService(this, serviceIntent);
        statusDot.setBackgroundResource(R.drawable.dot_active);
        Toast.makeText(this, "Background location tracking started", Toast.LENGTH_SHORT).show();
    }

    private void stopTrackingService() {
        stopService(new Intent(this, LocationForegroundService.class));
        statusDot.setBackgroundResource(R.drawable.dot_inactive);
        Toast.makeText(this, "Background location tracking stopped", Toast.LENGTH_SHORT).show();
    }
}