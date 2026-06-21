package com.sudiptaroy.locationtracker;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sudiptaroy.locationtracker.adapter.LocationAdapter;
import com.sudiptaroy.locationtracker.db.AppDatabase;

public class MainActivity extends AppCompatActivity {

    private LocationAdapter adapter;

    // Step 3 (Android 10+ only): background location must be requested in its own dialog,
    // after foreground location has already been granted.
    private final ActivityResultLauncher<String> backgroundPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> startTrackingService());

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

        AppDatabase.getInstance(this).locationDao().getAllLocations()
                .observe(this, locations -> adapter.setItems(locations));

        Button btnStart = findViewById(R.id.btnStart);
        Button btnStop = findViewById(R.id.btnStop);
        Button btnSettings = findViewById(R.id.btnSettings);

        btnStart.setOnClickListener(v -> requestPermissionsAndStart());
        btnStop.setOnClickListener(v -> stopTrackingService());
        btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        requestNotificationPermissionIfNeeded();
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

    private void startTrackingService() {
        Intent serviceIntent = new Intent(this, LocationForegroundService.class);
        ContextCompat.startForegroundService(this, serviceIntent);
        Toast.makeText(this, "Background location tracking started", Toast.LENGTH_SHORT).show();
    }

    private void stopTrackingService() {
        stopService(new Intent(this, LocationForegroundService.class));
        Toast.makeText(this, "Background location tracking stopped", Toast.LENGTH_SHORT).show();
    }
}
