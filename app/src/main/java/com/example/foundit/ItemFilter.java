package com.example.foundit;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import org.osmdroid.config.Configuration;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

import java.util.Calendar;
import java.util.Locale;

public class ItemFilter {

    private final Fragment fragment;

    private String name = "";
    private String category = "";
    private String location = "";
    private String date = "";

    private GeoPoint center;
    private int radiusIndex = 1;

    private final int[] radii = {500, 1000, 2000, 5000};

    private final String[] categories = {
            "All categories",
            "Documents",
            "Electronics",
            "Keys",
            "Bags & Wallets",
            "Clothing",
            "Jewelry",
            "Accessories",
            "Other"
    };

    private final ActivityResultLauncher<String[]> permissionLauncher;
    private Runnable afterPermission;

    private LocationManager manager;
    private LocationListener listener;

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private Runnable timeout;

    public ItemFilter(Fragment fragment) {

        this.fragment = fragment;

        permissionLauncher = fragment.registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {

                    Runnable action = afterPermission;
                    afterPermission = null;

                    if (action == null || !fragment.isAdded()) {
                        return;
                    }

                    if (hasLocationPermission()) {
                        action.run();
                    } else {
                        message("Location permission denied");
                    }
                });
    }

    public Cursor getItems(DatabaseHelper db, String type) {

        return db.getFilteredItems(
                type, name, category, location, date);
    }

    public boolean matchesLocation(Cursor c) {

        if (center == null) {
            return true;
        }

        double lat = c.getDouble(
                c.getColumnIndexOrThrow("latitude"));

        double lon = c.getDouble(
                c.getColumnIndexOrThrow("longitude"));

        float[] result = new float[1];

        Location.distanceBetween(
                center.getLatitude(),
                center.getLongitude(),
                lat,
                lon,
                result
        );

        return result[0] <= radii[radiusIndex];
    }

    public void show(Runnable refresh) {

        Context context = fragment.requireContext();

        View view = fragment.getLayoutInflater()
                .inflate(R.layout.dialog_filter_items, null);

        EditText nameInput =
                view.findViewById(R.id.filterNameInput);

        EditText locationInput =
                view.findViewById(R.id.filterLocationInput);

        Spinner categorySpinner =
                view.findViewById(R.id.filterCategorySpinner);

        Spinner radiusSpinner =
                view.findViewById(R.id.filterRadiusSpinner);

        Button dateButton =
                view.findViewById(R.id.filterDateButton);

        Button mapButton =
                view.findViewById(R.id.filterMapButton);

        Button gpsButton =
                view.findViewById(R.id.filterGpsButton);

        Button clearLocation =
                view.findViewById(R.id.filterClearLocation);

        Button clearDate =
                view.findViewById(R.id.filterClearDate);

        TextView selected =
                view.findViewById(R.id.filterSelectedLocation);

        nameInput.setText(name);
        locationInput.setText(location);

        setOptions(categorySpinner, categories);

        for (int i = 1; i < categories.length; i++) {

            if (categories[i].equals(category)) {
                categorySpinner.setSelection(i);
            }
        }

        setOptions(radiusSpinner,
                new String[]{"500 m", "1 km", "2 km", "5 km"});

        radiusSpinner.setSelection(radiusIndex);

        String[] draftDate = {date};
        GeoPoint[] draftCenter = {center};

        dateButton.setText(
                date.isEmpty() ? "Any date" : date);

        selected.setText(locationText(center));

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setView(view)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Clear filters", (d, w) -> {

                    name = "";
                    category = "";
                    location = "";
                    date = "";
                    center = null;
                    radiusIndex = 1;

                    refresh.run();
                })
                .setPositiveButton("Apply", (d, w) -> {

                    name = nameInput.getText()
                            .toString().trim();

                    location = locationInput.getText()
                            .toString().trim();

                    if (categorySpinner.getSelectedItemPosition() == 0) {
                        category = "";
                    } else {
                        category = categorySpinner
                                .getSelectedItem().toString();
                    }

                    date = draftDate[0];
                    center = draftCenter[0];

                    radiusIndex =
                            radiusSpinner.getSelectedItemPosition();

                    refresh.run();

                }).create();

        dateButton.setOnClickListener(v -> {

            Calendar now = Calendar.getInstance();

            DatePickerDialog picker =
                    new DatePickerDialog(context,
                            (p, y, m, day) -> {

                                draftDate[0] = String.format(
                                        Locale.US,
                                        "%04d-%02d-%02d",
                                        y, m + 1, day);

                                dateButton.setText(draftDate[0]);

                            },
                            now.get(Calendar.YEAR),
                            now.get(Calendar.MONTH),
                            now.get(Calendar.DAY_OF_MONTH));

            picker.getDatePicker().setMaxDate(
                    System.currentTimeMillis());

            picker.show();
        });

        clearDate.setOnClickListener(v -> {

            draftDate[0] = "";
            dateButton.setText("Any date");
        });

        mapButton.setOnClickListener(v -> {

            stopLocation();
            afterPermission = null;

            chooseOnMap(
                    draftCenter[0],
                    radii[radiusSpinner.getSelectedItemPosition()],
                    point -> {

                        draftCenter[0] = point;
                        selected.setText(locationText(point));
                    });
        });

        gpsButton.setOnClickListener(v -> {

            Runnable action = () -> {

                if (dialog.isShowing()) {

                    currentLocation(point -> {

                        if (dialog.isShowing()) {

                            draftCenter[0] = point;

                            selected.setText(
                                    "My location: " +
                                            locationText(point));
                        }
                    });
                }
            };

            if (hasLocationPermission()) {

                action.run();

            } else {

                afterPermission = action;

                permissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
            }
        });

        clearLocation.setOnClickListener(v -> {

            stopLocation();
            afterPermission = null;
            draftCenter[0] = null;

            selected.setText(locationText(null));
        });

        dialog.setOnDismissListener(d -> {

            afterPermission = null;
            stopLocation();
        });

        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setTextColor(Color.parseColor("#D63384"));

        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                .setTextColor(Color.parseColor("#A64B75"));

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                .setTextColor(Color.parseColor("#D63384"));
    }

    private void setOptions(Spinner spinner, String[] options) {

        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(
                        fragment.requireContext(),
                        android.R.layout.simple_spinner_item,
                        options);

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinner.setAdapter(adapter);
    }

    private String locationText(GeoPoint point) {

        if (point == null) {
            return "No radius filter selected";
        }

        return String.format(
                Locale.US,
                "%.5f, %.5f",
                point.getLatitude(),
                point.getLongitude());
    }

    public interface PointSelected {
        void selected(GeoPoint point);
    }

    public void chooseOnMap(GeoPoint initial,
                            PointSelected callback) {

        chooseOnMap(initial, 0, callback);
    }

    public void chooseOnMap(GeoPoint initial,
                            int radius,
                            PointSelected callback) {

        Context context = fragment.requireContext();

        Configuration.getInstance().load(
                context,
                context.getSharedPreferences(
                        "osm", Context.MODE_PRIVATE));

        Configuration.getInstance().setUserAgentValue(
                "FoundIt/1.0 (com.example.foundit)");

        LinearLayout layout = new LinearLayout(context);

        layout.setOrientation(LinearLayout.VERTICAL);

        MapView map = new MapView(context);

        layout.addView(map,
                new LinearLayout.LayoutParams(-1, dp(350)));

        TextView attribution = new TextView(context);

        attribution.setText("© OpenStreetMap contributors");
        attribution.setTextSize(12);

        layout.addView(attribution);

        map.setTileSource(new XYTileSource(
                "OpenStreetMap",
                0, 19, 256, ".png",
                new String[]{"https://tile.openstreetmap.org/"}
        ));

        map.setMultiTouchControls(true);
        map.getController().setZoom(14.0);

        if (initial == null) {

            map.getController().setCenter(
                    new GeoPoint(41.9981, 21.4254));

        } else {

            map.getController().setCenter(initial);
        }

        Marker marker = new Marker(map);

        marker.setAnchor(
                Marker.ANCHOR_CENTER,
                Marker.ANCHOR_BOTTOM);

        marker.setTitle("Selected location");

        GeoPoint[] point = {initial};

        Polygon circle = new Polygon(map);

        circle.getFillPaint().setColor(
                Color.parseColor("#33D63384"));

        circle.getOutlinePaint().setColor(
                Color.parseColor("#D63384"));

        circle.getOutlinePaint().setStrokeWidth(3f);

        circle.setOnClickListener(
                (polygon, mapView, position) -> false);

        if (initial != null) {

            if (radius > 0) {

                circle.setPoints(
                        Polygon.pointsAsCircle(initial, radius));

                map.getOverlays().add(circle);
            }

            marker.setPosition(initial);

            map.getOverlays().add(marker);
        }

        MapEventsReceiver receiver = new MapEventsReceiver() {

            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {

                point[0] = p;

                marker.setPosition(p);

                if (radius > 0) {

                    circle.setPoints(
                            Polygon.pointsAsCircle(p, radius));

                    if (!map.getOverlays().contains(circle)) {

                        map.getOverlays().add(0, circle);
                    }
                }

                if (!map.getOverlays().contains(marker)) {

                    map.getOverlays().add(marker);
                }

                map.invalidate();

                return true;
            }

            @Override
            public boolean longPressHelper(GeoPoint p) {
                return false;
            }
        };

        map.getOverlays().add(
                0, new MapEventsOverlay(receiver));

        String title = "Choose location";

        if (radius > 0) {

            title = "Choose location - " +
                    (radius / 1000.0) + " km";
        }

        AlertDialog dialog =
                new AlertDialog.Builder(context)
                        .setTitle(title)
                        .setView(layout)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Confirm", null)
                        .create();

        dialog.setOnDismissListener(d -> {

            map.onPause();
            map.onDetach();
        });

        dialog.show();

        map.onResume();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setTextColor(Color.parseColor("#D63384"));

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {

                    if (point[0] == null) {

                        message("Tap on the map first");

                        return;
                    }

                    callback.selected(point[0]);

                    dialog.dismiss();
                });
    }

    private boolean hasFinePermission() {

        return ContextCompat.checkSelfPermission(
                fragment.requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasLocationPermission() {

        return hasFinePermission() ||
                ContextCompat.checkSelfPermission(
                        fragment.requireContext(),
                        Manifest.permission.ACCESS_COARSE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private void currentLocation(PointSelected callback) {

        stopLocation();

        manager = (LocationManager) fragment.requireContext()
                .getSystemService(Context.LOCATION_SERVICE);

        if (manager == null || !hasLocationPermission()) {
            return;
        }

        String provider;

        if (hasFinePermission() &&
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {

            provider = LocationManager.GPS_PROVIDER;

        } else if (manager.isProviderEnabled(
                LocationManager.NETWORK_PROVIDER)) {

            provider = LocationManager.NETWORK_PROVIDER;

        } else {

            message("Enable location services or choose on the map");

            return;
        }

        listener = new LocationListener() {

            @Override
            public void onLocationChanged(Location l) {

                if (listener != this) {
                    return;
                }

                stopLocation();

                callback.selected(new GeoPoint(
                        l.getLatitude(),
                        l.getLongitude()));

                if (l.hasAccuracy() && l.getAccuracy() > 500) {

                    message("Location is approximate. Try a larger radius.");
                }
            }

            @Override
            public void onProviderEnabled(String p) {
            }

            @Override
            public void onProviderDisabled(String p) {

                if (listener != this) {
                    return;
                }

                stopLocation();

                message("Location disabled");
            }

            @Override
            public void onStatusChanged(String p, int s, Bundle b) {
            }
        };

        timeout = () -> {

            stopLocation();

            message("Location unavailable. Try again or choose on the map");
        };

        try {

            manager.requestLocationUpdates(
                    provider,
                    0L,
                    0f,
                    listener,
                    Looper.getMainLooper());

            handler.postDelayed(timeout, 20000);

            message("Getting current location...");

        } catch (SecurityException | IllegalArgumentException e) {

            stopLocation();

            message("Cannot access location");
        }
    }

    private void stopLocation() {

        if (timeout != null) {

            handler.removeCallbacks(timeout);
            timeout = null;
        }

        if (manager != null && listener != null) {

            try {

                manager.removeUpdates(listener);

            } catch (SecurityException ignored) {
            }
        }

        listener = null;
    }

    private void message(String text) {

        if (fragment.isAdded()) {

            Toast.makeText(
                    fragment.requireContext(),
                    text,
                    Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) {

        return (int) (value *
                fragment.getResources()
                        .getDisplayMetrics().density);
    }
}