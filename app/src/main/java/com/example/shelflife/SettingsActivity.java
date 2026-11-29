package com.example.shelflife;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.work.WorkManager;

import com.example.shelflife.data.AppDatabase;
import com.example.shelflife.data.ExpiryItem;
import com.example.shelflife.databinding.ActivitySettingsBinding;
import com.example.shelflife.worker.NotificationScheduler;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SettingsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivitySettingsBinding binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        binding.switchDailyAlerts.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                NotificationScheduler.scheduleWorker(this);
                Toast.makeText(this, "Daily alerts enabled.", Toast.LENGTH_SHORT).show();
            } else {
                WorkManager.getInstance(this).cancelUniqueWork(NotificationScheduler.WORK_NAME);
                Toast.makeText(this, "Daily alerts disabled.", Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnExportCsv.setOnClickListener(v -> exportDataAsCsv());

        binding.btnClearDb.setOnClickListener(v -> showClearDatabaseDialog());
    }

    private void exportDataAsCsv() {
        new Thread(() -> {
            AppDatabase db = AppDatabase.getDatabase(this);
            List<ExpiryItem> items = db.expiryDao().getAllItemsSync();

            if (items == null || items.isEmpty()) {
                runOnUiThread(() -> Toast.makeText(this, "No items available to export.", Toast.LENGTH_SHORT).show());
                return;
            }

            StringBuilder csvContent = new StringBuilder();
            csvContent.append("ID,Item Name,Category,Expiry Date,Timestamp\n");

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

            for (ExpiryItem item : items) {
                String dateStr = sdf.format(new Date(item.getExpiryTimestamp()));
                csvContent.append(item.getId()).append(",")
                        .append("\"").append(item.getItemName().replace("\"", "\"\"")).append("\",")
                        .append("\"").append(item.getCategory().replace("\"", "\"\"")).append("\",")
                        .append(dateStr).append(",")
                        .append(item.getExpiryTimestamp()).append("\n");
            }

            try {
                File exportDir = new File(getCacheDir(), "exports");
                if (!exportDir.exists() && !exportDir.mkdirs()) {
                    runOnUiThread(() -> Toast.makeText(this, "Unable to create export folder", Toast.LENGTH_SHORT).show());
                    return;
                }

                File csvFile = new File(exportDir, "shelflife_inventory.csv");
                FileOutputStream fos = new FileOutputStream(csvFile);
                fos.write(csvContent.toString().getBytes());
                fos.close();

                Uri fileUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", csvFile);

                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("text/csv");
                shareIntent.putExtra(Intent.EXTRA_SUBJECT, "ShelfLife Inventory Export");
                shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                runOnUiThread(() -> startActivity(Intent.createChooser(shareIntent, "Export CSV File")));

            } catch (IOException e) {
                runOnUiThread(() -> Toast.makeText(this, "Export failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void showClearDatabaseDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Clear Database")
                .setMessage("Are you sure you want to permanently delete all items from your local database?")
                .setPositiveButton("Delete All", (dialog, which) -> new Thread(() -> {
                    AppDatabase.getDatabase(this).expiryDao().deleteAllItems();
                    runOnUiThread(() -> Toast.makeText(this, "Database cleared successfully.", Toast.LENGTH_SHORT).show());
                }).start())
                .setNegativeButton("Cancel", null)
                .show();
    }
}
