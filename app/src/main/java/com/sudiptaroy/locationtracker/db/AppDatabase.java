package com.sudiptaroy.locationtracker.db;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Database(entities = {LocationEntity.class}, version = 1, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

    private static volatile AppDatabase INSTANCE;

    // Single background thread for all writes so inserts don't block the main/service thread
    public static final ExecutorService databaseWriteExecutor = Executors.newSingleThreadExecutor();

    public abstract LocationDao locationDao();

    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(context.getApplicationContext(),
                                    AppDatabase.class, "location_tracker_db")
                            .build();
                }
            }
        }
        return INSTANCE;
    }
}
