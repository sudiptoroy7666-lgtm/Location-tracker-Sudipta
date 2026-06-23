package com.sudiptaroy.locationtracker.db;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface LocationDao {

    @Insert
    void insert(LocationEntity location);

    @Query("SELECT * FROM location_records ORDER BY timestamp DESC")
    LiveData<List<LocationEntity>> getAllLocations();

    // Keeps the table from growing forever. Must only be called from a background
    // thread (see AppDatabase.databaseWriteExecutor) - never from the main thread.
    @Query("DELETE FROM location_records WHERE timestamp < :cutoffTimestamp")
    void deleteOlderThan(long cutoffTimestamp);
}