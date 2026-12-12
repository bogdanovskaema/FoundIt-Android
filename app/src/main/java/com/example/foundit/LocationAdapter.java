package com.example.foundit;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

public class LocationAdapter extends RecyclerView.Adapter<LocationAdapter.LocationViewHolder> {

    String[] names;
    String[] descriptions;

    public LocationAdapter(String[] names, String[] descriptions) {
        this.names = names;
        this.descriptions = descriptions;
    }

    @NonNull
    @Override
    public LocationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {

        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_location, parent, false);

        return new LocationViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull LocationViewHolder holder, int position) {

        holder.name.setText(names[position]);
        holder.description.setText(descriptions[position]);
    }

    @Override
    public int getItemCount() {
        return names.length;
    }

    public static class LocationViewHolder extends RecyclerView.ViewHolder {

        TextView name;
        TextView description;

        public LocationViewHolder(@NonNull View itemView) {
            super(itemView);

            name = itemView.findViewById(R.id.locationName);
            description = itemView.findViewById(R.id.locationDescription);
        }
    }
}
