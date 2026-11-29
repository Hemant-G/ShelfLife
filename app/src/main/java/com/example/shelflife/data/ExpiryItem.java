package com.example.shelflife.data;

import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "expiry_items", indices = {@Index(value = {"barcode"})})
public class ExpiryItem {
    @PrimaryKey(autoGenerate = true)
    private int id;
    private String itemName;
    private String category;
    private long expiryTimestamp;
    private String barcode;
    private boolean isConsumed;

    public ExpiryItem(String itemName, String category, long expiryTimestamp, String barcode, boolean isConsumed) {
        this.itemName = itemName;
        this.category = category;
        this.expiryTimestamp = expiryTimestamp;
        this.barcode = barcode != null ? barcode : "";
        this.isConsumed = isConsumed;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public long getExpiryTimestamp() { return expiryTimestamp; }
    public void setExpiryTimestamp(long expiryTimestamp) { this.expiryTimestamp = expiryTimestamp; }
    public String getBarcode() { return barcode; }
    public void setBarcode(String barcode) { this.barcode = barcode != null ? barcode : ""; }
    public boolean isConsumed() { return isConsumed; }
    public void setConsumed(boolean consumed) { isConsumed = consumed; }
}
