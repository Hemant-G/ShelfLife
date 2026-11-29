package com.example.shelflife;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.media.Image;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;

import com.example.shelflife.data.AppDatabase;
import com.example.shelflife.data.ExpiryItem;
import com.example.shelflife.databinding.ActivityScannerBinding;
import com.example.shelflife.databinding.DialogAddItemBinding;
import com.example.shelflife.ocr.BarcodeLookupManager;
import com.example.shelflife.ocr.Gs1Parser;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ScannerActivity extends AppCompatActivity {
    private static final String TAG = "ScannerActivity";

    private enum Mode {
        NEW_ITEM,
        CONSUMED_ITEM
    }

    private ActivityScannerBinding binding;
    private Camera camera;
    private ExecutorService cameraExecutor;
    private BarcodeScanner barcodeScanner;

    private Mode currentMode = Mode.NEW_ITEM;
    private boolean isTorchOn = false;
    private boolean isScanningAllowed = true;

    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    startCamera();
                } else {
                    Toast.makeText(this, "Camera permission required.", Toast.LENGTH_SHORT).show();
                    finish();
                }
            });

    private final ActivityResultLauncher<String> galleryLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    processGalleryImage(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityScannerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        cameraExecutor = Executors.newSingleThreadExecutor();
        barcodeScanner = BarcodeScanning.getClient();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA);
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnTorch.setOnClickListener(v -> toggleTorch());
        binding.btnGallery.setOnClickListener(v -> galleryLauncher.launch("image/*"));
        binding.btnManual.setOnClickListener(v -> showAddDialog("", System.currentTimeMillis() + (7L * 24 * 60 * 60 * 1000)));

        binding.fabCapture.setOnClickListener(v -> {
            showAddDialog("", System.currentTimeMillis() + (7L * 24 * 60 * 60 * 1000));
        });

        // Mode switch listeners
        binding.chipModeNew.setOnClickListener(v -> setScannerMode(Mode.NEW_ITEM));
        binding.chipModeConsumed.setOnClickListener(v -> setScannerMode(Mode.CONSUMED_ITEM));

        setScannerMode(Mode.NEW_ITEM);
    }

    private void setScannerMode(Mode mode) {
        currentMode = mode;
        if (mode == Mode.NEW_ITEM) {
            binding.tvModeTitle.setText("🟢 Adding New Item");
            binding.tvModeTitle.setTextColor(ContextCompat.getColor(this, R.color.mint_accent));
            binding.targetFrame.setBackgroundResource(R.drawable.scanner_frame);
            binding.tvModeBanner.setText("Align Barcode to add new item");
            binding.chipModeNew.setChecked(true);
        } else {
            binding.tvModeTitle.setText("🔵 Scanning Consumed Item");
            binding.tvModeTitle.setTextColor(ContextCompat.getColor(this, R.color.blue_checkout));
            binding.targetFrame.setBackgroundResource(R.drawable.scanner_frame_blue);
            binding.tvModeBanner.setText("Align Barcode to mark item as consumed");
            binding.chipModeConsumed.setChecked(true);
        }
        isScanningAllowed = true;
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(binding.viewFinder.getSurfaceProvider());

                ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

                imageAnalysis.setAnalyzer(cameraExecutor, imageProxy -> {
                    @OptIn(markerClass = ExperimentalGetImage.class)
                    Image mediaImage = imageProxy.getImage();
                    if (mediaImage != null && isScanningAllowed) {
                        InputImage image = InputImage.fromMediaImage(mediaImage, imageProxy.getImageInfo().getRotationDegrees());
                        barcodeScanner.process(image)
                                .addOnSuccessListener(barcodes -> {
                                    if (!barcodes.isEmpty() && isScanningAllowed) {
                                        for (Barcode barcode : barcodes) {
                                            String rawValue = barcode.getRawValue();
                                            if (rawValue != null && !rawValue.trim().isEmpty()) {
                                                isScanningAllowed = false;
                                                runOnUiThread(() -> handleScannedBarcode(rawValue));
                                                break;
                                            }
                                        }
                                    }
                                })
                                .addOnCompleteListener(task -> imageProxy.close());
                    } else {
                        imageProxy.close();
                    }
                });

                CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;
                cameraProvider.unbindAll();
                camera = cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);

            } catch (ExecutionException | InterruptedException e) {
                Log.e(TAG, "Error starting camera", e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void handleScannedBarcode(String rawValue) {
        Gs1Parser.Gs1Result gs1 = Gs1Parser.parse(rawValue);
        String gtin = gs1.getGtin();

        if (currentMode == Mode.NEW_ITEM) {
            triggerFeedback();
            long defaultExpiry = System.currentTimeMillis() + (7L * 24 * 60 * 60 * 1000);
            showAddDialog(gtin, defaultExpiry);
        } else { // Mode.CONSUMED_ITEM
            processConsumedBarcode(gtin);
        }
    }

    private void processConsumedBarcode(String scannedBarcode) {
        new Thread(() -> {
            AppDatabase db = AppDatabase.getDatabase(this);
            ExpiryItem item = db.expiryDao().getActiveItemByBarcode(scannedBarcode);
            runOnUiThread(() -> {
                if (item != null) {
                    triggerFeedback();
                    new Thread(() -> {
                        db.expiryDao().markAsConsumed(item.getId());
                        runOnUiThread(() -> {
                            Toast.makeText(ScannerActivity.this, "Marked '" + item.getItemName() + "' as consumed!", Toast.LENGTH_SHORT).show();
                            binding.getRoot().postDelayed(() -> isScanningAllowed = true, 1500);
                        });
                    }).start();
                } else {
                    showItemNotFoundDialog(scannedBarcode);
                }
            });
        }).start();
    }

    private void showItemNotFoundDialog(String scannedBarcode) {
        new AlertDialog.Builder(this)
                .setTitle("Item Not Found")
                .setMessage("Item (Barcode: " + scannedBarcode + ") is not found in active inventory. Add it to pantry?")
                .setPositiveButton("Add Item", (dialog, which) -> {
                    setScannerMode(Mode.NEW_ITEM);
                    showAddDialog(scannedBarcode, System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000);
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    binding.getRoot().postDelayed(() -> isScanningAllowed = true, 1000);
                })
                .setOnCancelListener(dialog -> {
                    binding.getRoot().postDelayed(() -> isScanningAllowed = true, 1000);
                })
                .show();
    }

    private void triggerFeedback() {
        try {
            ToneGenerator toneGen = new ToneGenerator(AudioManager.STREAM_MUSIC, 100);
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 150);

            Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vibrator.vibrate(100);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error triggering haptic/audio feedback", e);
        }
    }

    private void toggleTorch() {
        if (camera != null && camera.getCameraInfo().hasFlashUnit()) {
            isTorchOn = !isTorchOn;
            camera.getCameraControl().enableTorch(isTorchOn);
            binding.btnTorch.setImageResource(isTorchOn ? R.drawable.ic_flash_on : R.drawable.ic_flash_off);
        } else {
            Toast.makeText(this, "Flash not available on device", Toast.LENGTH_SHORT).show();
        }
    }

    private void processGalleryImage(Uri uri) {
        try {
            Bitmap bitmap;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri));
            } else {
                bitmap = MediaStore.Images.Media.getBitmap(getContentResolver(), uri);
            }
            InputImage image = InputImage.fromBitmap(bitmap, 0);
            barcodeScanner.process(image)
                    .addOnSuccessListener(barcodes -> {
                        if (!barcodes.isEmpty()) {
                            for (Barcode barcode : barcodes) {
                                String rawValue = barcode.getRawValue();
                                if (rawValue != null && !rawValue.isEmpty()) {
                                    handleScannedBarcode(rawValue);
                                    return;
                                }
                            }
                        }
                        Toast.makeText(this, "No barcode detected in selected image.", Toast.LENGTH_SHORT).show();
                    })
                    .addOnFailureListener(e -> Toast.makeText(this, "Failed to scan gallery image.", Toast.LENGTH_SHORT).show());
        } catch (IOException e) {
            Toast.makeText(this, "Failed to load image from gallery", Toast.LENGTH_SHORT).show();
        }
    }

    private void showAddDialog(String defaultBarcode, long expiryTimestamp) {
        DialogAddItemBinding dialogBinding = DialogAddItemBinding.inflate(getLayoutInflater());
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogBinding.getRoot())
                .setCancelable(true)
                .setOnDismissListener(d -> {
                    binding.getRoot().postDelayed(() -> isScanningAllowed = true, 1000);
                })
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        if (defaultBarcode != null && !defaultBarcode.isEmpty()) {
            dialogBinding.editBarcode.setText(defaultBarcode);
            fetchAndSetProductName(defaultBarcode, dialogBinding);
        }

        dialogBinding.editBarcode.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s != null && s.length() >= 8) {
                    fetchAndSetProductName(s.toString().trim(), dialogBinding);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        String[] categories = {"Groceries", "Pharma", "Cosmetics", "Other"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, categories);
        dialogBinding.autoCategory.setAdapter(adapter);
        dialogBinding.autoCategory.setText(categories[0], false);

        final long[] selectedTimestamp = {expiryTimestamp};
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.US);
        dialogBinding.tvScannedDate.setText("Expiry Date: " + sdf.format(new Date(selectedTimestamp[0])));

        dialogBinding.layoutDateSelect.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(selectedTimestamp[0]);
            DatePickerDialog datePickerDialog = new DatePickerDialog(
                    ScannerActivity.this,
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

        dialogBinding.btnRescan.setOnClickListener(v -> dialog.dismiss());

        dialogBinding.btnSave.setOnClickListener(v -> {
            String name = dialogBinding.editItemName.getText() != null ? dialogBinding.editItemName.getText().toString().trim() : "";
            String barcode = dialogBinding.editBarcode.getText() != null ? dialogBinding.editBarcode.getText().toString().trim() : "";
            String category = dialogBinding.autoCategory.getText().toString().trim();

            if (name.isEmpty()) name = "Scanned Item";
            if (category.isEmpty()) category = "Groceries";

            ExpiryItem item = new ExpiryItem(name, category, selectedTimestamp[0], barcode, false);
            new Thread(() -> {
                AppDatabase.getDatabase(this).expiryDao().insert(item);
                runOnUiThread(() -> {
                    dialog.dismiss();
                    Toast.makeText(ScannerActivity.this, "Saved to Shelf!", Toast.LENGTH_SHORT).show();
                    finish();
                });
            }).start();
        });

        dialog.show();
    }

    private void fetchAndSetProductName(String barcode, DialogAddItemBinding dialogBinding) {
        BarcodeLookupManager.fetchProductName(barcode, new BarcodeLookupManager.LookupCallback() {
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

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
        if (barcodeScanner != null) {
            barcodeScanner.close();
        }
    }
}
