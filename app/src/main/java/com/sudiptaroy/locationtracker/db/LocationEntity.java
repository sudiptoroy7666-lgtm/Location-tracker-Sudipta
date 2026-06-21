package com.sudiptaroy.locationtracker.db;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "location_records")
public class LocationEntity {

    @PrimaryKey(autoGenerate = true)
    public int id;

    public double latitude;
    public double longitude;
    public long timestamp;

    public LocationEntity(double latitude, double longitude, long timestamp) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.timestamp = timestamp;
    }
}
