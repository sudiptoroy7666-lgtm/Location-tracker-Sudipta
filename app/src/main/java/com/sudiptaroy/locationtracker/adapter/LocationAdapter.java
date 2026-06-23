package com.sudiptaroy.locationtracker.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.sudiptaroy.locationtracker.R;
import com.sudiptaroy.locationtracker.db.LocationEntity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Uses ListAdapter + DiffUtil instead of a plain RecyclerView.Adapter with
 * notifyDataSetChanged(), so the list only re-binds rows that actually changed
 * instead of the entire table on every single fetch.
 */
public class LocationAdapter extends ListAdapter<LocationEntity, LocationAdapter.ViewHolder> {

    private static final DiffUtil.ItemCallback<LocationEntity> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<LocationEntity>() {
                @Override
                public boolean areItemsTheSame(@NonNull LocationEntity oldItem, @NonNull LocationEntity newItem) {
                    return oldItem.id == newItem.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull LocationEntity oldItem, @NonNull LocationEntity newItem) {
                    return oldItem.latitude == newItem.latitude
                            && oldItem.longitude == newItem.longitude
                            && oldItem.timestamp == newItem.timestamp;
                }
            };

    public LocationAdapter() {
        super(DIFF_CALLBACK);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_location, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        LocationEntity item = getItem(position);
        String time = new SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault())
                .format(new Date(item.timestamp));
        holder.coords.setText(String.format(Locale.US, "%.5f, %.5f", item.latitude, item.longitude));
        holder.time.setText(time);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView coords, time;

        ViewHolder(View itemView) {
            super(itemView);
            coords = itemView.findViewById(R.id.tvCoords);
            time = itemView.findViewById(R.id.tvTime);
        }
    }
}