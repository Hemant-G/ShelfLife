package com.example.shelflife.ocr;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Gs1Parser {

    public static class Gs1Result {
        private final String gtin;
        private final String rawValue;

        public Gs1Result(String gtin, String rawValue) {
            this.gtin = gtin;
            this.rawValue = rawValue;
        }

        public String getGtin() { return gtin; }
        public String getRawValue() { return rawValue; }
    }

    public static Gs1Result parse(String rawBarcode) {
        if (rawBarcode == null || rawBarcode.trim().isEmpty()) {
            return new Gs1Result("", "");
        }

        String cleaned = rawBarcode.trim();
        String gtin = "";

        // 1. Parenthesized GS1 GTIN format: e.g. (01)08901234567890
        Matcher parenGtin = Pattern.compile("\\(01\\)(\\d{14})").matcher(cleaned);
        if (parenGtin.find()) {
            gtin = parenGtin.group(1);
        }

        // 2. Unparenthesized GS1 string: e.g. 0108901234567890...
        if (gtin.isEmpty()) {
            if (cleaned.startsWith("01") && cleaned.length() >= 16) {
                gtin = cleaned.substring(2, 16);
            } else {
                // Standard 1D / 2D barcode value
                gtin = cleaned;
            }
        }

        return new Gs1Result(gtin, rawBarcode);
    }
}
