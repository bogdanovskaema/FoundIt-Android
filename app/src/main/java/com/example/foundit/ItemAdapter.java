package com.example.foundit;

import android.content.Context;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.graphics.Color;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;

public class ItemAdapter
        extends RecyclerView.Adapter<ItemAdapter.ItemViewHolder> {

    private final Context context;
    private final ArrayList<Item> items;
    private final long currentUserId;
    private final long selectedItemId;

    public ItemAdapter(Context context,
                       ArrayList<Item> items,
                       long currentUserId,
                       long selectedItemId) {

        this.context = context;
        this.items = items;
        this.currentUserId = currentUserId;
        this.selectedItemId = selectedItemId;
    }

    @NonNull
    @Override
    public ItemViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent, int viewType) {

        View view = LayoutInflater.from(context)
                .inflate(R.layout.item_card, parent, false);

        return new ItemViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull ItemViewHolder holder, int position) {

        Item item = items.get(position);

        holder.name.setText(item.name);

        holder.itemView.findViewById(R.id.cardShareButton)
                .setOnClickListener(v ->
                        CloudItems.share(context, item.id));

        holder.description.setText(item.description);

        holder.location.setText("Location: " + item.location);

        holder.card.setOnClickListener(v -> {

            Intent intent = new Intent(
                    context, DetailsActivity.class);

            intent.putExtra("item_id", item.id);

            context.startActivity(intent);
        });

        if (item.id == selectedItemId) {

            holder.card.setStrokeColor(
                    Color.parseColor("#D63384"));

            holder.card.setStrokeWidth(dp(3));

        } else {

            holder.card.setStrokeWidth(0);
        }

        holder.image.setImageDrawable(null);
        holder.image.setVisibility(View.GONE);

        if (item.imageUri != null && !item.imageUri.isEmpty()) {

            try {

                holder.image.setImageURI(Uri.parse(item.imageUri));

                if (holder.image.getDrawable() != null) {

                    holder.image.setVisibility(View.VISIBLE);
                }

            } catch (SecurityException e) {

                holder.image.setVisibility(View.GONE);
            }
        }

        holder.phone.setVisibility(View.GONE);
        holder.callButton.setVisibility(View.GONE);
        holder.callButton.setOnClickListener(null);

        if (item.phone != null && !item.phone.isEmpty()) {

            holder.phone.setText("Contact: " + item.phone);

            holder.phone.setVisibility(View.VISIBLE);
            holder.callButton.setVisibility(View.VISIBLE);

            holder.callButton.setOnClickListener(v -> {

                Intent intent = new Intent(
                        Intent.ACTION_DIAL,
                        Uri.fromParts("tel", item.phone, null));

                try {

                    context.startActivity(intent);

                } catch (ActivityNotFoundException e) {

                    Toast.makeText(context,
                            "Phone app unavailable",
                            Toast.LENGTH_SHORT).show();
                }
            });
        }

        ContactEmail.bind(
                holder.itemView,
                item.id,
                R.id.cardEmail,
                R.id.cardEmailButton);

        View edit = holder.itemView.findViewById(R.id.cardEditButton);

        edit.setVisibility(View.GONE);
        edit.setOnClickListener(null);

        holder.returnedButton.setVisibility(View.GONE);
        holder.deleteButton.setVisibility(View.GONE);

        holder.returnedButton.setOnClickListener(null);
        holder.deleteButton.setOnClickListener(null);

        if (currentUserId != -1 && currentUserId == item.userId) {

            edit.setVisibility(View.VISIBLE);

            edit.setOnClickListener(v ->
                    EditItemDialog.open(context, item.id));

            holder.returnedButton.setVisibility(View.VISIBLE);

            holder.deleteButton.setVisibility(View.VISIBLE);

            holder.returnedButton.setOnClickListener(v ->
                    markAsReturned(item));

            holder.deleteButton.setOnClickListener(v ->
                    deleteItem(item));
        }
    }

    private void markAsReturned(Item item) {

        String message;

        if ("LOST".equals(item.type)) {

            message = "Has the item been returned to you?";

        } else {

            message = "Have you returned the item to its owner?";
        }

        new AlertDialog.Builder(context)
                .setTitle("Mark as Returned?")
                .setMessage(message)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Yes", (dialog, which) -> {

                    CloudItems.change(context, item.id, false, error -> {

                        if (error != null) {

                            Toast.makeText(context, error,
                                    Toast.LENGTH_LONG).show();

                        } else {

                            Toast.makeText(context,
                                    "Item successfully returned!",
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                }).show();
    }

    private void deleteItem(Item item) {

        new AlertDialog.Builder(context)
                .setTitle("Delete item?")
                .setMessage("Are you sure?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> {

                    CloudItems.change(context, item.id, true, error -> {

                        if (error != null) {

                            Toast.makeText(context, error,
                                    Toast.LENGTH_LONG).show();

                        } else {

                            Toast.makeText(context,
                                    "Item deleted!",
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                }).show();
    }

    private void removeFromList(Item item) {

        int position = items.indexOf(item);

        if (position != -1) {

            items.remove(position);

            notifyItemRemoved(position);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private int dp(int value) {

        return (int) (value *
                context.getResources()
                        .getDisplayMetrics().density);
    }

    public static class ItemViewHolder
            extends RecyclerView.ViewHolder {

        MaterialCardView card;
        ImageView image;

        TextView name;
        TextView description;
        TextView location;
        TextView phone;

        Button callButton;
        Button returnedButton;
        Button deleteButton;

        public ItemViewHolder(@NonNull View itemView) {

            super(itemView);

            card = itemView.findViewById(R.id.itemCard);

            image = itemView.findViewById(R.id.cardImage);

            name = itemView.findViewById(R.id.cardName);

            description = itemView.findViewById(R.id.cardDescription);

            location = itemView.findViewById(R.id.cardLocation);

            phone = itemView.findViewById(R.id.cardPhone);

            callButton = itemView.findViewById(R.id.cardCallButton);

            returnedButton =
                    itemView.findViewById(R.id.cardReturnedButton);

            deleteButton =
                    itemView.findViewById(R.id.cardDeleteButton);
        }
    }
}