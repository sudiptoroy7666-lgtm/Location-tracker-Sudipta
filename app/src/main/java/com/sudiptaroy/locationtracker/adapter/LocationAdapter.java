package com.sudiptaroy.locationtracker.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.sudiptaroy.locationtracker.R;
import com.sudiptaroy.locationtracker.db.LocationEntity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LocationAdapter extends RecyclerView.Adapter<LocationAdapter.ViewHolder> {

    private List<LocationEntity> items;

    public void setItems(List<LocationEntity> items) {
        this.items = items;
        notifyDataSetChanged();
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
        LocationEntity item = items.get(position);
        String time = new SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault())
                .format(new Date(item.timestamp));
        holder.coords.setText(String.format(Locale.US, "%.5f, %.5f", item.latitude, item.longitude));
        holder.time.setText(time);
    }

    @Override
    public int getItemCount() {
        return items == null ? 0 : items.size();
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
