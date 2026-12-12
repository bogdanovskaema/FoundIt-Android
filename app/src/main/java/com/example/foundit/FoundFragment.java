package com.example.foundit;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.database.Cursor;
import android.os.Bundle;
import android.graphics.Color;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.LinearLayoutManager;

import org.osmdroid.util.GeoPoint;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

public class FoundFragment extends Fragment {

    private String imageUri = "";
    private ImageView imagePreview;
    private GeoPoint selectedLocation;
    private RecyclerView recyclerView;
    private TextView totalFoundCount;
    private String selectedDate = "";
    private Uri cameraUri;

    private final ItemFilter itemFilter = new ItemFilter(this);

    private final ActivityResultLauncher<Uri> cameraLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.TakePicture(),
                    success -> {

                        if (success && cameraUri != null) {

                            imageUri = cameraUri.toString();

                            if (imagePreview != null) {
                                imagePreview.setImageURI(cameraUri);
                                imagePreview.setVisibility(View.VISIBLE);
                            }
                        }
                    });

    private final ActivityResultLauncher<String[]> imagePicker =
            registerForActivityResult(
                    new ActivityResultContracts.OpenDocument(),
                    uri -> {

                        if (uri != null) {

                            try {

                                requireContext().getContentResolver()
                                        .takePersistableUriPermission(
                                                uri,
                                                Intent.FLAG_GRANT_READ_URI_PERMISSION);

                                imageUri = uri.toString();

                                if (imagePreview != null) {
                                    imagePreview.setImageURI(uri);
                                    imagePreview.setVisibility(View.VISIBLE);
                                }

                            } catch (SecurityException e) {

                                Toast.makeText(requireContext(),
                                        "Cannot access photo!",
                                        Toast.LENGTH_SHORT).show();
                            }
                        }
                    });

    @Override
    public View onCreateView(LayoutInflater inflater,
                             ViewGroup container,
                             Bundle savedInstanceState) {

        View view = inflater.inflate(
                R.layout.fragment_found, container, false);

        Button addFoundButton =
                view.findViewById(R.id.addFoundButton);

        Button filterButton =
                view.findViewById(R.id.filterFoundButton);

        totalFoundCount =
                view.findViewById(R.id.totalFoundCount);

        recyclerView =
                view.findViewById(R.id.recyclerFoundItems);

        recyclerView.setLayoutManager(
                new LinearLayoutManager(requireContext()));

        addFoundButton.setOnClickListener(v -> showAddDialog());

        filterButton.setOnClickListener(v ->
                itemFilter.show(this::loadItems));

        return view;
    }

    @Override
    public void onResume() {

        super.onResume();
        loadItems();
    }

    private void showImageOptions() {

        String[] options = {
                "Take a photo",
                "Choose from gallery"
        };

        new AlertDialog.Builder(requireContext())
                .setTitle("Select image")
                .setItems(options, (dialog, which) -> {

                    if (which == 0) {
                        openCamera();
                    } else {
                        imagePicker.launch(new String[]{"image/*"});
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openCamera() {

        try {

            File directory = new File(
                    requireContext().getFilesDir(), "photos");

            if (!directory.exists()) {
                directory.mkdirs();
            }

            File photo = File.createTempFile(
                    "foundit_", ".jpg", directory);

            cameraUri = FileProvider.getUriForFile(
                    requireContext(),
                    requireContext().getPackageName() + ".fileprovider",
                    photo);

            cameraLauncher.launch(cameraUri);

        } catch (IOException | ActivityNotFoundException |
                 IllegalArgumentException | SecurityException e) {

            Toast.makeText(requireContext(),
                    "Cannot open camera!",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void showAddDialog() {

        imageUri = "";
        selectedLocation = null;
        selectedDate = "";
        cameraUri = null;

        View dialogView = getLayoutInflater()
                .inflate(R.layout.dialog_add_item, null);

        TextView dialogTitle =
                dialogView.findViewById(R.id.dialogTitle);

        dialogTitle.setText("Add Found Item");

        EditText nameInput =
                dialogView.findViewById(R.id.itemNameInput);

        Spinner categorySpinner =
                dialogView.findViewById(R.id.itemCategorySpinner);

        String[] categories = {
                "Select category",
                "Documents",
                "Electronics",
                "Keys",
                "Bags & Wallets",
                "Clothing",
                "Jewelry",
                "Accessories",
                "Other"
        };

        ArrayAdapter<String> categoryAdapter =
                new ArrayAdapter<>(requireContext(),
                        android.R.layout.simple_spinner_item,
                        categories);

        categoryAdapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        categorySpinner.setAdapter(categoryAdapter);

        EditText descriptionInput =
                dialogView.findViewById(R.id.itemDescriptionInput);

        EditText locationInput =
                dialogView.findViewById(R.id.itemLocationInput);

        locationInput.setHint("Found at location");

        EditText phoneInput =
                dialogView.findViewById(R.id.itemPhoneInput);

        CheckBox showEmail =
                dialogView.findViewById(R.id.itemShowEmail);

        TextView emailPreview =
                dialogView.findViewById(R.id.itemEmailPreview);

        long currentUserId = requireContext()
                .getSharedPreferences(
                        "session", Context.MODE_PRIVATE)
                .getLong("user_id", -1);

        try (DatabaseHelper db =
                     new DatabaseHelper(requireContext());
             Cursor c = db.getUserById(currentUserId)) {

            if (c.moveToFirst()) {

                String accountEmail = c.getString(
                        c.getColumnIndexOrThrow("email"));

                emailPreview.setText(
                        accountEmail +
                                "\nYour email will be visible to other users.");

            } else {

                showEmail.setEnabled(false);
            }
        }

        showEmail.setOnCheckedChangeListener(
                (button, checked) -> emailPreview.setVisibility(
                        checked ? View.VISIBLE : View.GONE));

        imagePreview =
                dialogView.findViewById(R.id.itemImagePreview);

        Button selectImageButton =
                dialogView.findViewById(R.id.selectImageButton);

        Button selectLocationButton =
                dialogView.findViewById(R.id.selectLocationButton);

        Button selectDateButton =
                dialogView.findViewById(R.id.selectDateButton);

        TextView dateLabel =
                dialogView.findViewById(R.id.itemDateLabel);

        dateLabel.setText("Date found");

        selectDateButton.setOnClickListener(v -> {

            Calendar calendar = Calendar.getInstance();

            DatePickerDialog picker = new DatePickerDialog(
                    requireContext(),
                    (dateView, year, month, day) -> {

                        selectedDate = String.format(
                                Locale.US, "%04d-%02d-%02d",
                                year, month + 1, day);

                        selectDateButton.setText(selectedDate);

                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH));

            picker.getDatePicker().setMaxDate(
                    System.currentTimeMillis());

            picker.show();
        });

        selectImageButton.setOnClickListener(v ->
                showImageOptions());

        selectLocationButton.setOnClickListener(v ->
                itemFilter.chooseOnMap(selectedLocation, point -> {

                    selectedLocation = point;

                    if (locationInput.getText()
                            .toString().trim().isEmpty()) {

                        locationInput.setText("Selected on map");
                    }
                }));

        AlertDialog dialog =
                new AlertDialog.Builder(requireContext())
                        .setView(dialogView)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Publish item", null)
                        .create();

        dialog.show();

        dialog.setOnDismissListener(d -> imagePreview = null);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setTextColor(Color.parseColor("#D63384"));

        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                .setTextColor(Color.parseColor("#A64B75"));

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {

                    String name =
                            nameInput.getText().toString().trim();

                    String description =
                            descriptionInput.getText().toString().trim();

                    String location =
                            locationInput.getText().toString().trim();

                    String phone =
                            phoneInput.getText().toString().trim();

                    String category =
                            categorySpinner.getSelectedItem().toString();

                    if (name.isEmpty() || description.isEmpty()
                            || location.isEmpty()) {

                        Toast.makeText(requireContext(),
                                "Please fill all required fields!",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (categorySpinner.getSelectedItemPosition() == 0) {

                        Toast.makeText(requireContext(),
                                "Please select a category!",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (selectedDate.isEmpty()) {

                        Toast.makeText(requireContext(),
                                "Please select a date!",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (selectedLocation == null) {

                        Toast.makeText(requireContext(),
                                "Please choose a location on the map!",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }

                    long userId = requireContext()
                            .getSharedPreferences(
                                    "session", Context.MODE_PRIVATE)
                            .getLong("user_id", -1);

                    if (userId == -1 || userId != currentUserId) {

                        Toast.makeText(requireContext(),
                                "Please log in first!",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }

                    View publishButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                    publishButton.setEnabled(false);
                    CloudItems.publish(requireContext(), name, description, "FOUND", location,
                            selectedLocation.getLatitude(), selectedLocation.getLongitude(), selectedDate,
                            imageUri, phone, category, showEmail.isChecked(), error -> {
                        publishButton.setEnabled(true);
                        if (!isAdded()) return;
                        if (error == null) {
                            Toast.makeText(requireContext(), "Item published!", Toast.LENGTH_SHORT).show();
                            dialog.dismiss();
                        } else Toast.makeText(requireContext(), error, Toast.LENGTH_LONG).show();
                    });
                });
    }

    private void updateTotalCount() {

        if (!isAdded() || getView() == null) {
            return;
        }

        try (DatabaseHelper db =
                     new DatabaseHelper(requireContext())) {

            totalFoundCount.setText(
                    "Total found items: " + db.getFoundCount());
        }
    }

    public void openFilters() { if (isAdded() && getView() != null) itemFilter.show(this::loadItems); }
    public void refreshOnline() { loadItems(); }

    private void loadItems() {

        if (!isAdded() || getView() == null) {
            return;
        }

        ArrayList<Item> items = new ArrayList<>();

        DatabaseHelper db =
                new DatabaseHelper(requireContext());

        totalFoundCount.setText(
                "Total found items: " + db.getFoundCount());

        Cursor c = itemFilter.getItems(db, "FOUND");

        long userId = requireContext()
                .getSharedPreferences(
                        "session", Context.MODE_PRIVATE)
                .getLong("user_id", -1);

        long selectedItemId = -1;

        if (getArguments() != null) {

            selectedItemId =
                    getArguments().getLong("item_id", -1);
        }

        int selectedPosition = -1;

        while (c.moveToNext()) {

            if (!itemFilter.matchesLocation(c)) {
                continue;
            }

            long id =
                    c.getLong(c.getColumnIndexOrThrow("id"));

            long ownerId =
                    c.getLong(c.getColumnIndexOrThrow("user_id"));

            String name =
                    c.getString(c.getColumnIndexOrThrow("name"));

            String description =
                    c.getString(c.getColumnIndexOrThrow("description"));

            String type =
                    c.getString(c.getColumnIndexOrThrow("type"));

            String location =
                    c.getString(c.getColumnIndexOrThrow("location"));

            String photo =
                    c.getString(c.getColumnIndexOrThrow("image_uri"));

            String phone =
                    c.getString(c.getColumnIndexOrThrow("phone"));

            Item item = new Item(
                    id, ownerId, name, description,
                    type, location, photo, phone);

            if (id == selectedItemId) {
                selectedPosition = items.size();
            }

            items.add(item);
        }

        c.close();
        db.close();

        ItemAdapter adapter = new ItemAdapter(
                requireContext(), items,
                userId, selectedItemId);

        adapter.registerAdapterDataObserver(
                new RecyclerView.AdapterDataObserver() {

                    @Override
                    public void onChanged() {
                        updateTotalCount();
                    }

                    @Override
                    public void onItemRangeRemoved(
                            int positionStart, int itemCount) {

                        updateTotalCount();
                    }
                });

        recyclerView.setAdapter(adapter);

        if (selectedPosition != -1) {
            recyclerView.scrollToPosition(selectedPosition);
        }
    }
}