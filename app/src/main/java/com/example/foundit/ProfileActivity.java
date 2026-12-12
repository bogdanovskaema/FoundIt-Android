package com.example.foundit;

import android.content.Context;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.card.MaterialCardView;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

public class ProfileActivity extends AppCompatActivity {

    private TextView username;
    private TextView email;
    private TextView initial;

    private ImageView profilePhoto;
    private Button changePhotoButton;

    private TextView lostCount;
    private TextView foundCount;
    private TextView returnedCount;

    private LinearLayout itemsContainer;

    private long userId = -1;
    private Uri cameraUri;

    private final ActivityResultLauncher<Uri> cameraLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.TakePicture(),
                    success -> {

                        if (success && cameraUri != null) {

                            saveProfilePhoto(cameraUri);

                        } else if (cameraUri != null) {

                            getContentResolver().delete(
                                    cameraUri, null, null);
                        }

                        cameraUri = null;
                    });

    private final ActivityResultLauncher<String[]> profileImagePicker =
            registerForActivityResult(
                    new ActivityResultContracts.OpenDocument(),
                    uri -> {

                        if (uri == null || userId == -1) {
                            return;
                        }

                        try {

                            getContentResolver()
                                    .takePersistableUriPermission(
                                            uri,
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION);

                            saveProfilePhoto(uri);

                        } catch (SecurityException e) {

                            Toast.makeText(this,
                                    "Cannot access photo!",
                                    Toast.LENGTH_SHORT).show();
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.profileRoot), (v, insets) -> {

                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());

                    v.setPadding(bars.left, bars.top,
                            bars.right, bars.bottom);

                    return insets;
                });

        username = findViewById(R.id.profileUsername);
        email = findViewById(R.id.profileEmail);
        initial = findViewById(R.id.profileInitial);

        profilePhoto = findViewById(R.id.profilePhoto);

        changePhotoButton =
                findViewById(R.id.profileChangePhotoButton);

        lostCount = findViewById(R.id.profileLostCount);
        foundCount = findViewById(R.id.profileFoundCount);
        returnedCount = findViewById(R.id.profileReturnedCount);

        itemsContainer =
                findViewById(R.id.profileItemsContainer);

        Button backButton =
                findViewById(R.id.profileBackButton);

        Button logoutButton =
                findViewById(R.id.profileLogoutButton);

        GradientDrawable circle = new GradientDrawable();

        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.parseColor("#F8BBD0"));

        profilePhoto.setBackground(circle);
        profilePhoto.setClipToOutline(true);

        backButton.setOnClickListener(v -> finish());

        logoutButton.setOnClickListener(v -> logout());

        userId = getSharedPreferences(
                "session", Context.MODE_PRIVATE)
                .getLong("user_id", -1);

        if (userId == -1) {

            openLogin();
            return;
        }

        if (savedInstanceState != null) {

            String savedUri =
                    savedInstanceState.getString("camera_uri");

            if (savedUri != null) {

                cameraUri = Uri.parse(savedUri);
            }
        }

        changePhotoButton.setOnClickListener(v ->
                showImageOptions());

        profilePhoto.setOnClickListener(v ->
                showImageOptions());

        initial.setOnClickListener(v ->
                showImageOptions());
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {

        super.onSaveInstanceState(outState);

        if (cameraUri != null) {

            outState.putString(
                    "camera_uri", cameraUri.toString());
        }
    }

    @Override
    protected void onResume() {

        super.onResume();

        if (userId != -1) {

            loadProfile();
            loadMyItems();
        }
    }

    private void showImageOptions() {

        String[] options = {
                "Take a photo",
                "Choose from gallery"
        };

        new AlertDialog.Builder(this)
                .setTitle("Profile photo")
                .setItems(options, (dialog, which) -> {

                    if (which == 0) {

                        openCamera();

                    } else {

                        profileImagePicker.launch(
                                new String[]{"image/*"});
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openCamera() {

        try {

            File directory = new File(
                    getFilesDir(), "photos");

            if (!directory.exists()) {

                directory.mkdirs();
            }

            File photo = File.createTempFile(
                    "profile_" + userId + "_",
                    ".jpg",
                    directory);

            cameraUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    photo);

            cameraLauncher.launch(cameraUri);

        } catch (IOException | ActivityNotFoundException |
                 IllegalArgumentException | SecurityException e) {

            Toast.makeText(this,
                    "Cannot open camera!",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void saveProfilePhoto(Uri uri) {

        if (userId == -1 || uri == null) {
            return;
        }

        boolean updated;

        try (DatabaseHelper db =
                     new DatabaseHelper(this)) {

            updated = db.updateProfileImage(
                    userId, uri.toString());
        }

        if (updated) {

            loadProfile();

            Toast.makeText(this,
                    "Profile photo updated!",
                    Toast.LENGTH_SHORT).show();

        } else {

            Toast.makeText(this,
                    "Error updating profile photo!",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void loadProfile() {

        try (DatabaseHelper db = new DatabaseHelper(this);
             Cursor c = db.getUserById(userId)) {

            if (c.moveToFirst()) {

                String userName = c.getString(
                        c.getColumnIndexOrThrow("username"));

                String userEmail = c.getString(
                        c.getColumnIndexOrThrow("email"));

                String imageUri = c.getString(
                        c.getColumnIndexOrThrow("profile_image_uri"));

                username.setText(userName);

                email.setText("Email: " + userEmail);

                if (userName != null && !userName.isEmpty()) {

                    initial.setText(
                            userName.substring(0, 1)
                                    .toUpperCase(Locale.ROOT));

                } else {

                    initial.setText("?");
                }

                showProfileImage(imageUri);
            }
        }
    }

    private void showProfileImage(String imageUri) {

        profilePhoto.setImageDrawable(null);

        profilePhoto.setVisibility(View.GONE);

        initial.setVisibility(View.VISIBLE);

        changePhotoButton.setText("Add profile photo");

        if (imageUri != null && !imageUri.isEmpty()) {

            try {

                profilePhoto.setImageURI(
                        Uri.parse(imageUri));

                if (profilePhoto.getDrawable() != null) {

                    profilePhoto.setVisibility(View.VISIBLE);

                    initial.setVisibility(View.GONE);

                    changePhotoButton.setText(
                            "Change profile photo");
                }

            } catch (SecurityException e) {

                profilePhoto.setImageDrawable(null);

                profilePhoto.setVisibility(View.GONE);

                initial.setVisibility(View.VISIBLE);
            }
        }
    }

    public void refreshOnline() { if (userId != -1) loadMyItems(); }

    private void loadMyItems() {

        itemsContainer.removeAllViews();

        DatabaseHelper db = new DatabaseHelper(this);

        Cursor c = db.getUserItems(userId);

        int lost = 0;
        int found = 0;
        int returned = 0;

        while (c.moveToNext()) {

            long itemId = c.getLong(
                    c.getColumnIndexOrThrow("id"));

            String name = c.getString(
                    c.getColumnIndexOrThrow("name"));

            String type = c.getString(
                    c.getColumnIndexOrThrow("type"));

            String status = c.getString(
                    c.getColumnIndexOrThrow("status"));

            String location = c.getString(
                    c.getColumnIndexOrThrow("location"));

            String category = c.getString(
                    c.getColumnIndexOrThrow("category"));

            String photo = c.getString(
                    c.getColumnIndexOrThrow("image_uri"));

            if ("RETURNED".equals(status)) {

                returned++;

            } else if ("LOST".equals(type)) {

                lost++;

            } else if ("FOUND".equals(type)) {

                found++;
            }

            MaterialCardView card =
                    new MaterialCardView(this);

            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);

            params.bottomMargin = dp(15);

            card.setLayoutParams(params);
            card.setRadius(dp(20));
            card.setCardElevation(dp(3));

            card.setCardBackgroundColor(
                    Color.parseColor("#FFF9FC"));

            LinearLayout content =
                    new LinearLayout(this);

            content.setOrientation(
                    LinearLayout.VERTICAL);

            if (photo != null && !photo.isEmpty()) {

                ImageView image = new ImageView(this);

                image.setLayoutParams(
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                dp(180)));

                image.setScaleType(
                        ImageView.ScaleType.CENTER_CROP);

                try {

                    image.setImageURI(Uri.parse(photo));

                    if (image.getDrawable() != null) {

                        content.addView(image);
                    }

                } catch (SecurityException e) {

                    image.setImageDrawable(null);
                }
            }

            LinearLayout details =
                    new LinearLayout(this);

            details.setOrientation(
                    LinearLayout.VERTICAL);

            details.setPadding(
                    dp(18), dp(14), dp(18), dp(14));

            details.addView(createText(
                    name, 22, "#D63384", true));

            details.addView(createText(
                    "Category: " + category,
                    15, "#94536F", false));

            details.addView(createText(
                    "Location: " + location,
                    15, "#94536F", false));

            if ("RETURNED".equals(status)) {

                details.addView(createText(
                        "Successfully returned!",
                        15, "#398357", true));

            } else {

                details.addView(createText(
                        type + " · ACTIVE",
                        15, "#D63384", true));
            }

            details.addView(createText(
                    "View details →",
                    14, "#A64B75", false));

            content.addView(details);

            card.addView(content);

            card.setClickable(true);
            card.setFocusable(true);

            card.setOnClickListener(v -> {

                Intent intent = new Intent(
                        this, DetailsActivity.class);

                intent.putExtra("item_id", itemId);

                startActivity(intent);
            });

            itemsContainer.addView(card);
        }

        c.close();
        db.close();

        lostCount.setText(String.valueOf(lost));
        foundCount.setText(String.valueOf(found));
        returnedCount.setText(String.valueOf(returned));

        if (itemsContainer.getChildCount() == 0) {

            itemsContainer.addView(createText(
                    "You have not reported any items yet.",
                    16, "#A64B75", false));
        }
    }

    private TextView createText(String text, int size,
                                String color, boolean bold) {

        TextView textView = new TextView(this);

        textView.setText(text);
        textView.setTextSize(size);
        textView.setTextColor(Color.parseColor(color));

        textView.setTypeface(
                Typeface.SERIF,
                bold ? Typeface.BOLD : Typeface.NORMAL);

        textView.setPadding(
                0, dp(6), 0, dp(4));

        return textView;
    }

    private void logout() {

        new AlertDialog.Builder(this)
                .setTitle("Log out?")
                .setMessage("Are you sure you want to log out?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Log out", (dialog, which) -> {

                    FoundItApp.logout(this);

                }).show();
    }

    private void openLogin() {

        Intent intent = new Intent(
                this, LoginActivity.class);

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK |
                        Intent.FLAG_ACTIVITY_CLEAR_TASK);

        startActivity(intent);

        finish();
    }

    private int dp(int value) {

        return (int) (value *
                getResources().getDisplayMetrics().density);
    }
}