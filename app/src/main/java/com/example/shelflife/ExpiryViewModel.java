package com.example.shelflife;

import android.app.Application;

import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.example.shelflife.data.ExpiryItem;
import com.example.shelflife.data.ExpiryRepository;

import java.util.List;

public class ExpiryViewModel extends AndroidViewModel {
    private final ExpiryRepository repository;
    private final LiveData<List<ExpiryItem>> allActiveItems;

    public ExpiryViewModel(Application application) {
        super(application);
        repository = new ExpiryRepository(application);
        allActiveItems = repository.getAllActiveItems();
    }

    public LiveData<List<ExpiryItem>> getAllActiveItems() {
        return allActiveItems;
    }

    public void insert(ExpiryItem item) {
        repository.insert(item);
    }

    public void delete(ExpiryItem item) {
        repository.delete(item);
    }

    public enum Urgency { FRESH, EXPIRING_SOON, EXPIRED }

    public static Urgency getUrgency(long expiryTimestamp) {
        long now = System.currentTimeMillis();
        long remaining = expiryTimestamp - now;
        long sevenDaysMillis = 7L * 24 * 60 * 60 * 1000;

        if (remaining < 0) return Urgency.EXPIRED;
        if (remaining <= sevenDaysMillis) return Urgency.EXPIRING_SOON;
        return Urgency.FRESH;
    }
}
