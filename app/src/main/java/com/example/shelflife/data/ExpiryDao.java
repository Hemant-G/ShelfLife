package com.example.shelflife.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface ExpiryDao {
    @Query("SELECT * FROM expiry_items WHERE isConsumed = 0 ORDER BY expiryTimestamp ASC")
    LiveData<List<ExpiryItem>> getAllActiveItems();

    @Query("SELECT * FROM expiry_items ORDER BY expiryTimestamp ASC")
    LiveData<List<ExpiryItem>> getAllItems();

    @Query("SELECT * FROM expiry_items WHERE isConsumed = 0 ORDER BY expiryTimestamp ASC")
    List<ExpiryItem> getAllItemsSync(); // For background worker

    @Query("SELECT * FROM expiry_items WHERE barcode = :scannedBarcode AND isConsumed = 0 LIMIT 1")
    ExpiryItem getActiveItemByBarcode(String scannedBarcode);

    @Query("UPDATE expiry_items SET isConsumed = 1 WHERE id = :id")
    void markAsConsumed(int id);

    @Insert
    void insert(ExpiryItem item);

    @Delete
    void delete(ExpiryItem item);

    @Query("DELETE FROM expiry_items")
    void deleteAllItems();
}
