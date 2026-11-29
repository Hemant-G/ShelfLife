package com.example.shelflife;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.shelflife.data.AppDatabase;
import com.example.shelflife.data.ExpiryItem;
import com.example.shelflife.databinding.ActivityMainBinding;
import com.example.shelflife.databinding.DialogAddItemBinding;
import com.example.shelflife.ocr.BarcodeLookupManager;
import com.example.shelflife.worker.NotificationScheduler;
import com.google.android.material.chip.Chip;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private ExpiryAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        NotificationScheduler.scheduleWorker(this);

        adapter = new ExpiryAdapter(this);
        binding.recyclerView.setLayoutManager(new LinearLayoutManager(this));
        binding.recyclerView.setAdapter(adapter);

        // Connect consume button on card
        adapter.setOnItemConsumeListener(item -> {
            new Thread(() -> {
                AppDatabase.getDatabase(MainActivity.this).expiryDao().markAsConsumed(item.getId());
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, "Marked '" + item.getItemName() + "' as consumed!", Toast.LENGTH_SHORT).show();
                });
            }).start();
        });

        ExpiryViewModel viewModel = new ViewModelProvider(this).get(ExpiryViewModel.class);
        viewModel.getAllActiveItems().observe(this, items -> {
            adapter.setItems(items);
            updateEmptyState();
        });

        // Search text watcher
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.setFilterQuery(s != null ? s.toString() : "");
                updateEmptyState();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        // Category filter chips
        binding.chipGroupCategory.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                adapter.setFilterCategory("All");
            } else {
                int checkedId = checkedIds.get(0);
                Chip chip = group.findViewById(checkedId);
                if (chip != null) {
                    adapter.setFilterCategory(chip.getText().toString());
                } else {
                    adapter.setFilterCategory("All");
                }
            }
            updateEmptyState();
        });

        // Manual Add FAB
        binding.fabAdd.setOnClickListener(v -> showManualAddDialog());

        // Camera Scanner FAB
        binding.fabScan.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, ScannerActivity.class)));

        // Settings Button
        binding.btnSettings.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, SettingsActivity.class)));
    }

    private void showManualAddDialog() {
        DialogAddItemBinding dialogBinding = DialogAddItemBinding.inflate(getLayoutInflater());
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogBinding.getRoot())
                .setCancelable(true)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        dialogBinding.tvDialogTitle.setText("Add New Item");

        dialogBinding.editBarcode.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s != null && s.length() >= 8) {
                    BarcodeLookupManager.fetchProductName(s.toString().trim(), new BarcodeLookupManager.LookupCallback() {
                        @Override
                        public void onProductFound(String productName, String category) {
                            runOnUiThread(() -> {
                                if (dialogBinding.editItemName.getText() == null || dialogBinding.editItemName.getText().toString().trim().isEmpty()) {
                                    dialogBinding.editItemName.setText(productName);
                                    if (category != null && !category.isEmpty()) {
                                        dialogBinding.autoCategory.setText(category, false);
                                    }
                                }
                            });
                        }

                        @Override
                        public void onNotFound() {}
                    });
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        String[] categories = {"Groceries", "Pharma", "Cosmetics", "Other"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, categories);
        dialogBinding.autoCategory.setAdapter(adapter);
        dialogBinding.autoCategory.setText(categories[0], false);

        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.DAY_OF_YEAR, 7);
        final long[] selectedTimestamp = {calendar.getTimeInMillis()};

        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.US);
        dialogBinding.tvScannedDate.setText("Expiry Date: " + sdf.format(new Date(selectedTimestamp[0])));

        dialogBinding.layoutDateSelect.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(selectedTimestamp[0]);
            DatePickerDialog datePickerDialog = new DatePickerDialog(
                    MainActivity.this,
                    (view, year, month, dayOfMonth) -> {
                        Calendar picked = Calendar.getInstance();
                        picked.set(year, month, dayOfMonth, 23, 59, 59);
                        selectedTimestamp[0] = picked.getTimeInMillis();
                        dialogBinding.tvScannedDate.setText("Expiry Date: " + sdf.format(new Date(selectedTimestamp[0])));
                    },
                    c.get(Calendar.YEAR),
                    c.get(Calendar.MONTH),
                    c.get(Calendar.DAY_OF_MONTH)
            );
            datePickerDialog.show();
        });

        dialogBinding.btnRescan.setVisibility(View.GONE);

        dialogBinding.btnSave.setOnClickListener(v -> {
            String name = dialogBinding.editItemName.getText() != null ? dialogBinding.editItemName.getText().toString().trim() : "";
            String barcode = dialogBinding.editBarcode.getText() != null ? dialogBinding.editBarcode.getText().toString().trim() : "";
            String category = dialogBinding.autoCategory.getText().toString().trim();

            if (name.isEmpty()) {
                dialogBinding.editItemName.setError("Item name required");
                return;
            }

            if (category.isEmpty()) category = "Groceries";

            ExpiryItem item = new ExpiryItem(name, category, selectedTimestamp[0], barcode, false);
            new Thread(() -> {
                AppDatabase.getDatabase(MainActivity.this).expiryDao().insert(item);
                runOnUiThread(() -> {
                    dialog.dismiss();
                    Toast.makeText(MainActivity.this, "Saved to Shelf!", Toast.LENGTH_SHORT).show();
                });
            }).start();
        });

        dialog.show();
    }

    private void updateEmptyState() {
        if (adapter.getItemCount() == 0) {
            binding.tvEmptyState.setVisibility(View.VISIBLE);
            binding.recyclerView.setVisibility(View.GONE);
        } else {
            binding.tvEmptyState.setVisibility(View.GONE);
            binding.recyclerView.setVisibility(View.VISIBLE);
        }
    }
}
