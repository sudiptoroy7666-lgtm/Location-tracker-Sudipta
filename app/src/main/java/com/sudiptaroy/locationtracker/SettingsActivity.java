package com.sudiptaroy.locationtracker;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.sudiptaroy.locationtracker.util.PrefsHelper;

public class SettingsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        EditText etInterval = findViewById(R.id.etInterval);
        Button btnSave = findViewById(R.id.btnSaveSettings);

        etInterval.setText(String.valueOf(PrefsHelper.getIntervalMinutes(this)));

        btnSave.setOnClickListener(v -> {
            String value = etInterval.getText().toString().trim();
            if (value.isEmpty()) {
                Toast.makeText(this, "Enter a value in minutes", Toast.LENGTH_SHORT).show();
                return;
            }

            long minutes;
            try {
                minutes = Long.parseLong(value);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Enter a valid number", Toast.LENGTH_SHORT).show();
                return;
            }

            if (minutes < PrefsHelper.MIN_INTERVAL_MINUTES || minutes > PrefsHelper.MAX_INTERVAL_MINUTES) {
                Toast.makeText(this, "Interval must be between " + PrefsHelper.MIN_INTERVAL_MINUTES +
                        " and " + PrefsHelper.MAX_INTERVAL_MINUTES + " minutes", Toast.LENGTH_LONG).show();
                return;
            }

            if (minutes < 2) {
                Toast.makeText(this, "Heads up: intervals under 2 minutes will noticeably drain the battery",
                        Toast.LENGTH_LONG).show();
            }

            // Writing this triggers the OnSharedPreferenceChangeListener inside
            // LocationForegroundService, so a running service picks it up immediately.
            PrefsHelper.setIntervalMinutes(this, minutes);
            Toast.makeText(this, "Saved. New interval: " + minutes + " min", Toast.LENGTH_SHORT).show();
            finish();
        });
    }
}