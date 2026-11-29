package com.example.shelflife.ocr;

import android.graphics.Bitmap;

@Deprecated
public class OcrManager {

    public interface OcrCallback {
        void onSuccess(long epochMillis, String originalText);
        void onFailure(Exception e);
    }

    /**
     * Deprecated: Text OCR has been replaced with GS1 Barcode Scanning (Gs1Parser).
     */
    @Deprecated
    public static void extractExpiryDate(Bitmap bitmap, int rotationDegrees, OcrCallback callback) {
        if (callback != null) {
            callback.onFailure(new Exception("Text OCR is deprecated. Please use GS1 Barcode Scanner."));
        }
    }
}
