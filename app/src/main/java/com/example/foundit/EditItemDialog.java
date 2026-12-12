package com.example.foundit;

import android.app.Dialog;
import android.app.DatePickerDialog;
import android.database.Cursor;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import androidx.core.content.FileProvider;

import com.google.firebase.auth.FirebaseUser;

import org.osmdroid.util.GeoPoint;

import java.io.File;
import java.util.Calendar;
import java.util.Locale;

public class EditItemDialog extends DialogFragment {

    private final ItemFilter mapPicker = new ItemFilter(this);
    private long itemId;
    private String selectedDate = "";
    private GeoPoint point;
    private String newPhoto;
    private Uri cameraUri;
    private ImageView preview;

    private final ActivityResultLauncher<String[]> gallery =
            registerForActivityResult(
                    new ActivityResultContracts.OpenDocument(), uri -> {
                        if (uri == null || !isAdded()) return;

                        try {
                            requireContext().getContentResolver()
                                    .takePersistableUriPermission(
                                            uri,
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION);

                            newPhoto = uri.toString();
                            showPhoto(newPhoto);

                        } catch (SecurityException e) {
                            message("Cannot access photo");
                        }
                    });

    private final ActivityResultLauncher<Uri> camera =
            registerForActivityResult(
                    new ActivityResultContracts.TakePicture(), success -> {

                        if (success && cameraUri != null) {
                            newPhoto = cameraUri.toString();
                            showPhoto(newPhoto);
                        }

                        cameraUri = null;
                    });

    public static void open(Context context, long id) {

        if (!(context instanceof FragmentActivity)) return;

        FragmentActivity activity = (FragmentActivity) context;

        if (activity.getSupportFragmentManager().isStateSaved()
                || activity.getSupportFragmentManager()
                .findFragmentByTag("edit_item") != null) return;

        EditItemDialog dialog = new EditItemDialog();

        Bundle args = new Bundle();
        args.putLong("item_id", id);

        dialog.setArguments(args);
        dialog.show(activity.getSupportFragmentManager(), "edit_item");
    }

    @Override
    public Dialog onCreateDialog(Bundle state) {

        Context context = requireContext();

        itemId = requireArguments().getLong("item_id");

        FirebaseUser user = CloudItems.verified(context);

        View form = android.view.LayoutInflater.from(context)
                .inflate(R.layout.dialog_add_item, null);

        TextView title = form.findViewById(R.id.dialogTitle);
        EditText name = form.findViewById(R.id.itemNameInput);
        EditText description = form.findViewById(R.id.itemDescriptionInput);
        EditText location = form.findViewById(R.id.itemLocationInput);
        EditText phone = form.findViewById(R.id.itemPhoneInput);
        Spinner category = form.findViewById(R.id.itemCategorySpinner);
        TextView date = form.findViewById(R.id.itemDateLabel);
        TextView emailPreview = form.findViewById(R.id.itemEmailPreview);
        CheckBox email = form.findViewById(R.id.itemShowEmail);
        Button photo = form.findViewById(R.id.selectImageButton);

        preview = form.findViewById(R.id.itemImagePreview);

        String[] categories = {
                "Documents",
                "Electronics",
                "Keys",
                "Bags & Wallets",
                "Clothing",
                "Jewelry",
                "Accessories",
                "Other"
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                context, android.R.layout.simple_spinner_item, categories);

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        category.setAdapter(adapter);

        title.setText("Edit item");
        photo.setText("Change / remove photo");

        try (DatabaseHelper db = new DatabaseHelper(context);
             Cursor c = db.getItemById(itemId)) {

            if (!c.moveToFirst() || user == null
                    || !user.getUid().equals(value(c, "owner_uid"))) {

                return new AlertDialog.Builder(context)
                        .setMessage("Only the author can edit this item.")
                        .setPositiveButton("OK", null)
                        .create();
            }

            name.setText(value(c, "name"));
            description.setText(value(c, "description"));
            location.setText(value(c, "location"));
            phone.setText(value(c, "phone"));

            int index = adapter.getPosition(value(c, "category"));

            category.setSelection(
                    index < 0 ? categories.length - 1 : index);

            selectedDate = value(c, "date");

            point = new GeoPoint(
                    c.getDouble(c.getColumnIndexOrThrow("latitude")),
                    c.getDouble(c.getColumnIndexOrThrow("longitude")));

            email.setChecked(!value(c, "contact_email").isEmpty());

            showPhoto(value(c, "image_uri"));
        }

        if (state != null) {

            selectedDate = state.getString("date", selectedDate);

            point = new GeoPoint(
                    state.getDouble("lat", point.getLatitude()),
                    state.getDouble("lon", point.getLongitude()));

            newPhoto = state.getString("new_photo");

            String pending = state.getString("camera_uri");

            if (pending != null) cameraUri = Uri.parse(pending);

            if (newPhoto != null) showPhoto(newPhoto);
        }

        date.setText("Date: " + selectedDate);

        emailPreview.setText(user.getEmail()
                + "\nYour email will be visible to other users.");

        emailPreview.setVisibility(
                email.isChecked() ? View.VISIBLE : View.GONE);

        email.setOnCheckedChangeListener((b, checked) ->
                emailPreview.setVisibility(
                        checked ? View.VISIBLE : View.GONE));

        form.findViewById(R.id.selectDateButton)
                .setOnClickListener(v -> {

                    Calendar cal = Calendar.getInstance();

                    try {
                        String[] parts = selectedDate.split("-");

                        cal.set(
                                Integer.parseInt(parts[0]),
                                Integer.parseInt(parts[1]) - 1,
                                Integer.parseInt(parts[2]));

                    } catch (Exception ignored) {
                    }

                    DatePickerDialog picker = new DatePickerDialog(
                            context, (p, y, m, d) -> {

                        selectedDate = String.format(
                                Locale.US, "%04d-%02d-%02d", y, m + 1, d);

                        date.setText("Date: " + selectedDate);

                    }, cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH));

                    picker.getDatePicker()
                            .setMaxDate(System.currentTimeMillis());

                    picker.show();
                });

        form.findViewById(R.id.selectLocationButton)
                .setOnClickListener(v ->
                        mapPicker.chooseOnMap(point, p -> {

                            point = p;

                            if (location.getText().toString().trim().isEmpty()) {
                                location.setText("Selected on map");
                            }
                        }));

        photo.setOnClickListener(v ->
                new AlertDialog.Builder(context)
                        .setTitle("Item photo")
                        .setItems(new String[]{
                                "Take a photo",
                                "Choose from gallery",
                                "Remove photo"
                        }, (d, w) -> {

                            if (w == 0) {
                                openCamera();

                            } else if (w == 1) {
                                gallery.launch(new String[]{"image/*"});

                            } else {
                                newPhoto = "";
                                showPhoto("");
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show());

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save changes", null)
                .create();

        dialog.setOnShowListener(v -> {

            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);

            save.setTextColor(Color.parseColor("#D63384"));

            save.setOnClickListener(b -> {

                String n = name.getText().toString().trim();
                String desc = description.getText().toString().trim();
                String loc = location.getText().toString().trim();
                String tel = phone.getText().toString().trim();

                if (n.isEmpty() || desc.isEmpty() || loc.isEmpty()
                        || selectedDate.isEmpty() || point == null) {

                    message("Complete the required fields");
                    return;
                }

                save.setEnabled(false);

                CloudItems.edit(
                        context,
                        itemId,
                        n,
                        desc,
                        loc,
                        point.getLatitude(),
                        point.getLongitude(),
                        selectedDate,
                        tel,
                        category.getSelectedItem().toString(),
                        email.isChecked(),
                        newPhoto,
                        error -> {

                            if (!isAdded()) return;

                            if (error != null) {

                                save.setEnabled(true);
                                message(error);

                            } else {

                                message("Changes saved!");

                                boolean details =
                                        requireActivity() instanceof DetailsActivity;

                                FragmentActivity activity = requireActivity();

                                dismissAllowingStateLoss();

                                if (details) activity.finish();
                            }
                        });
            });
        });

        return dialog;
    }

    @Override
    public void onSaveInstanceState(Bundle state) {

        super.onSaveInstanceState(state);

        state.putString("date", selectedDate);

        if (point != null) {
            state.putDouble("lat", point.getLatitude());
            state.putDouble("lon", point.getLongitude());
        }

        state.putString("new_photo", newPhoto);

        if (cameraUri != null) {
            state.putString("camera_uri", cameraUri.toString());
        }
    }

    private void openCamera() {

        try {
            File dir = new File(requireContext().getFilesDir(), "photos");
            dir.mkdirs();

            File file = File.createTempFile("edit_item_", ".jpg", dir);

            cameraUri = FileProvider.getUriForFile(
                    requireContext(),
                    requireContext().getPackageName() + ".fileprovider",
                    file);

            camera.launch(cameraUri);

        } catch (Exception e) {
            message("Cannot open camera");
        }
    }

    private void showPhoto(String uri) {

        if (preview == null) return;

        preview.setImageDrawable(null);
        preview.setVisibility(View.GONE);

        if (uri != null && !uri.isEmpty()) {

            try {
                preview.setImageURI(Uri.parse(uri));

                if (preview.getDrawable() != null) {
                    preview.setVisibility(View.VISIBLE);
                }

            } catch (Exception ignored) {
            }
        }
    }

    private static String value(Cursor c, String key) {
        String s = c.getString(c.getColumnIndexOrThrow(key));
        return s == null ? "" : s;
    }

    private void message(String s) {
        if (isAdded()) {
            Toast.makeText(requireContext(), s, Toast.LENGTH_LONG).show();
        }
    }
}