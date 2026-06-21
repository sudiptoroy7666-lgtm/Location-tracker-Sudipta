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

    @Query("SELECT COUNT(*) FROM location_records")
    int getCount();
}
