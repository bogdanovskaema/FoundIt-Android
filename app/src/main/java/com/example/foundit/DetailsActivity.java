package com.example.foundit;

import android.content.Context;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class DetailsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_details);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.detailsRoot), (v, insets) -> {

                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());

                    v.setPadding(bars.left, bars.top,
                            bars.right, bars.bottom);

                    return insets;
                });

        ImageView image = findViewById(R.id.detailsImage);

        TextView name = findViewById(R.id.detailsName);
        TextView category = findViewById(R.id.detailsCategory);
        TextView description = findViewById(R.id.detailsDescription);
        TextView location = findViewById(R.id.detailsLocation);
        TextView date = findViewById(R.id.detailsDate);
        TextView type = findViewById(R.id.detailsType);
        TextView status = findViewById(R.id.detailsStatus);
        TextView phone = findViewById(R.id.detailsPhone);

        Button callButton = findViewById(R.id.detailsCall);
        Button backButton = findViewById(R.id.detailsBack);

        Button returnedButton =
                findViewById(R.id.detailsReturnedButton);

        Button deleteButton =
                findViewById(R.id.detailsDeleteButton);

        backButton.setOnClickListener(v -> finish());

        long itemId = getIntent().getLongExtra("item_id", -1);

        long userId = getSharedPreferences(
                "session", Context.MODE_PRIVATE)
                .getLong("user_id", -1);

        if (itemId == -1) {

            finish();
            return;
        }

        try (DatabaseHelper db = new DatabaseHelper(this);
             Cursor c = db.getItemById(itemId)) {

            if (!c.moveToFirst()) {

                Toast.makeText(this,
                        "Item not found!",
                        Toast.LENGTH_SHORT).show();

                finish();
                return;
            }

            long ownerId = c.getLong(
                    c.getColumnIndexOrThrow("user_id"));

            String itemName = c.getString(
                    c.getColumnIndexOrThrow("name"));

            String itemCategory = c.getString(
                    c.getColumnIndexOrThrow("category"));

            String itemDescription = c.getString(
                    c.getColumnIndexOrThrow("description"));

            String itemLocation = c.getString(
                    c.getColumnIndexOrThrow("location"));

            String itemDate = c.getString(
                    c.getColumnIndexOrThrow("date"));

            String itemType = c.getString(
                    c.getColumnIndexOrThrow("type"));

            String itemStatus = c.getString(
                    c.getColumnIndexOrThrow("status"));

            String itemPhone = c.getString(
                    c.getColumnIndexOrThrow("phone"));

            String imageUri = c.getString(
                    c.getColumnIndexOrThrow("image_uri"));

            double latitude = c.getDouble(
                    c.getColumnIndexOrThrow("latitude"));

            double longitude = c.getDouble(
                    c.getColumnIndexOrThrow("longitude"));

            name.setText(itemName);

            category.setText("Category: " + itemCategory);

            description.setText(itemDescription);

            location.setText(
                    "Location: " + itemLocation +
                            "\nView on map →");

            location.setOnClickListener(v -> {

                if (latitude == 0.0 && longitude == 0.0) {

                    Toast.makeText(this,
                            "Location unavailable",
                            Toast.LENGTH_SHORT).show();

                    return;
                }

                Intent intent = new Intent(
                        this, HomeActivity.class);

                intent.putExtra("map_item_id", itemId);

                startActivity(intent);
            });

            date.setText("Date: " +
                    (itemDate == null || itemDate.isEmpty()
                            ? "Not specified" : itemDate));

            type.setText("Type: " + itemType);

            status.setText("Status: " + itemStatus);

            if (imageUri != null && !imageUri.isEmpty()) {

                try {

                    image.setImageURI(Uri.parse(imageUri));

                    if (image.getDrawable() != null) {

                        image.setVisibility(View.VISIBLE);
                    }

                } catch (SecurityException e) {

                    image.setVisibility(View.GONE);
                }
            }

            if (itemPhone != null && !itemPhone.isEmpty()) {

                phone.setText("Contact: " + itemPhone);

                phone.setVisibility(View.VISIBLE);

                callButton.setVisibility(View.VISIBLE);

                callButton.setOnClickListener(v -> {

                    Intent intent = new Intent(
                            Intent.ACTION_DIAL,
                            Uri.fromParts("tel", itemPhone, null));

                    try {

                        startActivity(intent);

                    } catch (ActivityNotFoundException e) {

                        Toast.makeText(this,
                                "Phone app unavailable",
                                Toast.LENGTH_SHORT).show();
                    }
                });

            } else {

                phone.setVisibility(View.GONE);
            }

            if (userId != -1 && userId == ownerId) {

                View edit = findViewById(R.id.detailsEditButton);

                edit.setVisibility(View.VISIBLE);

                edit.setOnClickListener(v ->
                        EditItemDialog.open(this, itemId));

                deleteButton.setVisibility(View.VISIBLE);

                if ("ACTIVE".equals(itemStatus)) {

                    returnedButton.setVisibility(View.VISIBLE);
                }

                returnedButton.setOnClickListener(v -> {

                    String message;

                    if ("LOST".equals(itemType)) {

                        message =
                                "Has the item been returned to you?";

                    } else {

                        message =
                                "Have you returned the item to its owner?";
                    }

                    new AlertDialog.Builder(this)
                            .setTitle("Mark as Returned?")
                            .setMessage(message)
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Yes", (d, which) -> {

                                CloudItems.change(
                                        this, itemId, false, error -> {

                                            if (error != null) {

                                                Toast.makeText(this, error,
                                                        Toast.LENGTH_LONG).show();

                                            } else {

                                                finish();
                                            }
                                        });
                            }).show();
                });

                deleteButton.setOnClickListener(v -> {

                    new AlertDialog.Builder(this)
                            .setTitle("Delete item?")
                            .setMessage("Are you sure?")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Delete", (d, which) -> {

                                CloudItems.change(
                                        this, itemId, true, error -> {

                                            if (error != null) {

                                                Toast.makeText(this, error,
                                                        Toast.LENGTH_LONG).show();

                                            } else {

                                                finish();
                                            }
                                        });
                            }).show();
                });
            }
        }

        findViewById(R.id.detailsShareButton)
                .setOnClickListener(v ->
                        CloudItems.share(this, itemId));

        ContactEmail.bind(
                findViewById(R.id.detailsRoot),
                itemId,
                R.id.detailsEmail,
                R.id.detailsEmailButton);
    }
}