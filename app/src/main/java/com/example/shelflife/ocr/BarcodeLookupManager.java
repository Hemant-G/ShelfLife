package com.example.shelflife.ocr;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class BarcodeLookupManager {
    private static final String TAG = "BarcodeLookup";

    public interface LookupCallback {
        void onProductFound(String productName, String category);
        void onNotFound();
    }

    public static void fetchProductName(String barcode, LookupCallback callback) {
        if (barcode == null || barcode.trim().isEmpty()) {
            if (callback != null) callback.onNotFound();
            return;
        }

        new Thread(() -> {
            String cleanBarcode = barcode.trim();
            Log.d(TAG, "Fetching OpenFoodFacts product info for barcode: " + cleanBarcode);

            ProductInfo info = fetchFromOpenFoodFacts(cleanBarcode);
            if (info != null && !info.name.isEmpty()) {
                Log.d(TAG, "Product match found: " + info.name + " (" + info.category + ")");
                if (callback != null) callback.onProductFound(info.name, info.category);
                return;
            }

            // Fallback: Try UPCItemDB
            ProductInfo upcInfo = fetchFromUpcItemDb(cleanBarcode);
            if (upcInfo != null && !upcInfo.name.isEmpty()) {
                Log.d(TAG, "UPCItemDB match found: " + upcInfo.name);
                if (callback != null) callback.onProductFound(upcInfo.name, upcInfo.category);
                return;
            }

            if (callback != null) callback.onNotFound();
        }).start();
    }

    private static class ProductInfo {
        final String name;
        final String category;

        ProductInfo(String name, String category) {
            this.name = name;
            this.category = category;
        }
    }

    private static ProductInfo fetchFromOpenFoodFacts(String barcode) {
        String[] endpoints = {
                "https://world.openfoodfacts.org/api/v2/product/" + barcode + ".json",
                "https://world.openfoodfacts.org/api/v0/product/" + barcode + ".json",
                "https://world.openbeautyfacts.org/api/v0/product/" + barcode + ".json"
        };

        for (String urlStr : endpoints) {
            JSONObject json = fetchJsonFromUrl(urlStr);
            if (json != null) {
                int status = json.optInt("status", 0);
                if (status == 1 && json.has("product")) {
                    try {
                        JSONObject product = json.getJSONObject("product");

                        String nameCandidate = product.optString("product_name", "").trim();
                        if (nameCandidate.isEmpty()) {
                            nameCandidate = product.optString("product_name_en", "").trim();
                        }
                        if (nameCandidate.isEmpty()) {
                            nameCandidate = product.optString("generic_name", "").trim();
                        }
                        if (nameCandidate.isEmpty()) {
                            nameCandidate = product.optString("generic_name_en", "").trim();
                        }

                        String brand = product.optString("brands", "").trim();
                        if (!brand.isEmpty() && !nameCandidate.isEmpty() && !nameCandidate.toLowerCase().contains(brand.toLowerCase())) {
                            nameCandidate = brand + " " + nameCandidate;
                        }

                        if (!nameCandidate.isEmpty()) {
                            String category = determineCategory(product);
                            return new ProductInfo(nameCandidate, category);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error parsing OpenFoodFacts product JSON: " + e.getMessage());
                    }
                }
            }
        }
        return null;
    }

    private static ProductInfo fetchFromUpcItemDb(String barcode) {
        String urlStr = "https://api.upcitemdb.com/prod/trial/lookup?upc=" + barcode;
        JSONObject json = fetchJsonFromUrl(urlStr);
        if (json != null && "OK".equalsIgnoreCase(json.optString("code"))) {
            JSONArray items = json.optJSONArray("items");
            if (items != null && items.length() > 0) {
                try {
                    JSONObject item = items.getJSONObject(0);
                    String title = item.optString("title", "").trim();
                    String brand = item.optString("brand", "").trim();

                    if (!brand.isEmpty() && !title.isEmpty() && !title.toLowerCase().contains(brand.toLowerCase())) {
                        title = brand + " " + title;
                    }

                    if (!title.isEmpty()) {
                        return new ProductInfo(title, "Groceries");
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error parsing UPCItemDB JSON: " + e.getMessage());
                }
            }
        }
        return null;
    }

    private static JSONObject fetchJsonFromUrl(String urlStr) {
        int maxRedirects = 5;
        String currentUrl = urlStr;

        for (int i = 0; i < maxRedirects; i++) {
            try {
                URL url = new URL(currentUrl);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "ShelfLifeApp - Android - Version 1.0 (contact@shelflife.org)");
                conn.setRequestProperty("Accept", "application/json");

                int responseCode = conn.getResponseCode();
                Log.d(TAG, "HTTP GET " + currentUrl + " -> Response Code: " + responseCode);

                if (responseCode == HttpURLConnection.HTTP_MOVED_PERM ||
                    responseCode == HttpURLConnection.HTTP_MOVED_TEMP ||
                    responseCode == 307 || responseCode == 308) {

                    String newUrl = conn.getHeaderField("Location");
                    if (newUrl != null && !newUrl.isEmpty()) {
                        Log.d(TAG, "Following HTTP redirect to: " + newUrl);
                        currentUrl = newUrl;
                        continue;
                    }
                }

                if (responseCode == 200) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder response = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        response.append(line);
                    }
                    reader.close();

                    return new JSONObject(response.toString());
                } else {
                    break;
                }
            } catch (Exception e) {
                Log.e(TAG, "HTTP Exception for URL " + currentUrl + ": " + e.getMessage());
                break;
            }
        }
        return null;
    }

    private static String determineCategory(JSONObject product) {
        try {
            String categories = product.optString("categories", "").toLowerCase();
            String tags = product.optString("categories_tags", "").toLowerCase();
            String combined = categories + " " + tags;

            if (combined.contains("beauty") || combined.contains("cosmetic") || combined.contains("shampoo") ||
                combined.contains("soap") || combined.contains("lotion") || combined.contains("skin")) {
                return "Cosmetics";
            }
            if (combined.contains("pharma") || combined.contains("medicine") || combined.contains("health") ||
                combined.contains("supplement") || combined.contains("vitamin") || combined.contains("drug")) {
                return "Pharma";
            }
        } catch (Exception ignored) {
        }
        return "Groceries";
    }
}
