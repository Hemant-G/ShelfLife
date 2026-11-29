package com.example.shelflife.data;

import android.app.Application;
import androidx.lifecycle.LiveData;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ExpiryRepository {
    private final ExpiryDao expiryDao;
    private final LiveData<List<ExpiryItem>> allActiveItems;
    private final ExecutorService executorService;

    public ExpiryRepository(Application application) {
        AppDatabase db = AppDatabase.getDatabase(application);
        expiryDao = db.expiryDao();
        allActiveItems = expiryDao.getAllActiveItems();
        executorService = Executors.newFixedThreadPool(2);
    }

    public LiveData<List<ExpiryItem>> getAllActiveItems() {
        return allActiveItems;
    }

    public void insert(ExpiryItem item) {
        executorService.execute(() -> expiryDao.insert(item));
    }

    public void delete(ExpiryItem item) {
        executorService.execute(() -> expiryDao.delete(item));
    }
}
