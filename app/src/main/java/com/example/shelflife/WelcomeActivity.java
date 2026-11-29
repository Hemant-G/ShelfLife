package com.example.shelflife;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.example.shelflife.databinding.ActivityWelcomeBinding;

public class WelcomeActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "ShelfLifePrefs";
    private static final String KEY_FIRST_RUN = "isFirstRun";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean isFirstRun = prefs.getBoolean(KEY_FIRST_RUN, true);

        // If not first run, transition straight to MainActivity
        if (!isFirstRun && !getIntent().getBooleanExtra("force_welcome", false)) {
            startMainActivity();
            finish();
            return;
        }

        ActivityWelcomeBinding binding = ActivityWelcomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnGetStarted.setOnClickListener(v -> {
            prefs.edit().putBoolean(KEY_FIRST_RUN, false).apply();
            startMainActivity();
            finish();
        });
    }

    private void startMainActivity() {
        Intent intent = new Intent(WelcomeActivity.this, MainActivity.class);
        startActivity(intent);
    }
}
