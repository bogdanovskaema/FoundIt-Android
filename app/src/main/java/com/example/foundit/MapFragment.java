package com.example.foundit;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.Fragment;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Overlay;

import java.util.ArrayList;

public class MapFragment extends Fragment {

    private MapView map;
    private LocationManager locationManager;
    private Marker myLocationMarker;
    private GeoPoint myLocation;

    private long selectedItemId = -1;
    private Marker selectedItemMarker;

    private boolean trackingLocation = false;
    private boolean centerOnLocation = true;
    private boolean focusOnItem = false;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> {

                        if (!isAdded() || map == null) {
                            return;
                        }

                        if (hasLocationPermission()) {

                            if (isResumed()) {
                                startLocation();
                            }

                        } else {

                            Toast.makeText(requireContext(),
                                    "Location permission denied",
                                    Toast.LENGTH_SHORT).show();
                        }
                    });

    private final LocationListener locationListener =
            new LocationListener() {

                @Override
                public void onLocationChanged(Location location) {

                    if (map == null || !trackingLocation) {
                        return;
                    }

                    myLocation = new GeoPoint(
                            location.getLatitude(),
                            location.getLongitude());

                    showMyLocation();

                    if (centerOnLocation) {

                        centerOnLocation = false;

                        showAllMarkers();
                    }
                }

                @Override
                public void onProviderEnabled(String provider) {
                }

                @Override
                public void onProviderDisabled(String provider) {

                    stopLocation();

                    if (map != null && myLocationMarker != null) {

                        myLocationMarker.closeInfoWindow();

                        map.getOverlays().remove(myLocationMarker);

                        myLocationMarker = null;

                        map.invalidate();
                    }

                    myLocation = null;
                }

                @Override
                public void onStatusChanged(
                        String provider, int status, Bundle extras) {
                }
            };

    @Override
    public View onCreateView(LayoutInflater inflater,
                             ViewGroup container,
                             Bundle savedInstanceState) {

        Configuration.getInstance().load(
                requireContext(),
                requireContext().getSharedPreferences(
                        "osm", Context.MODE_PRIVATE));

        Configuration.getInstance().setUserAgentValue(
                "FoundIt/1.0 (com.example.foundit)");

        View view = inflater.inflate(
                R.layout.fragment_map, container, false);

        map = view.findViewById(R.id.mapView);

        map.setTileSource(new XYTileSource(
                "OpenStreetMap",
                0, 19, 256, ".png",
                new String[]{"https://tile.openstreetmap.org/"}
        ));

        map.setMultiTouchControls(true);

        map.getController().setZoom(14.0);

        map.getController().setCenter(
                new GeoPoint(41.9981, 21.4254));

        if (getArguments() != null) {

            selectedItemId = getArguments()
                    .getLong("map_item_id", -1);
        }

        focusOnItem = selectedItemId != -1;

        centerOnLocation = !focusOnItem;

        locationManager = (LocationManager)
                requireContext().getSystemService(
                        Context.LOCATION_SERVICE);

        FrameLayout root = new FrameLayout(requireContext());

        root.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        MaterialButton locationButton =
                new MaterialButton(requireContext());

        locationButton.setText("My location");
        locationButton.setTextSize(14);
        locationButton.setAllCaps(false);

        locationButton.setTextColor(
                Color.parseColor("#D63384"));

        locationButton.setBackgroundTintList(
                ColorStateList.valueOf(
                        Color.parseColor("#FFF9FC")));

        locationButton.setCornerRadius(dp(25));

        locationButton.setStrokeColor(
                ColorStateList.valueOf(
                        Color.parseColor("#D63384")));

        locationButton.setStrokeWidth(dp(1));

        locationButton.setIconResource(
                android.R.drawable.ic_menu_mylocation);

        locationButton.setIconTint(
                ColorStateList.valueOf(
                        Color.parseColor("#D63384")));

        locationButton.setIconSize(dp(20));

        FrameLayout.LayoutParams buttonParams =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        dp(50));

        buttonParams.gravity =
                Gravity.BOTTOM | Gravity.END;

        buttonParams.setMargins(
                dp(16), dp(16), dp(24), dp(60));

        root.addView(locationButton, buttonParams);

        locationButton.setOnClickListener(v -> {

            focusOnItem = false;

            if (selectedItemMarker != null) {

                selectedItemMarker.closeInfoWindow();
            }

            centerOnLocation = true;

            if (hasLocationPermission()) {

                if (myLocation != null) {

                    centerOnLocation = false;

                    showMyLocation();
                    showAllMarkers();

                } else {

                    startLocation();

                    if (trackingLocation) {

                        Toast.makeText(requireContext(),
                                "Getting your location...",
                                Toast.LENGTH_SHORT).show();
                    }
                }

            } else {

                permissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
            }
        });

        return root;
    }

    private boolean hasFinePermission() {

        return ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasLocationPermission() {

        return hasFinePermission() ||
                ContextCompat.checkSelfPermission(
                        requireContext(),
                        Manifest.permission.ACCESS_COARSE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private void startLocation() {

        if (trackingLocation || locationManager == null
                || !hasLocationPermission()) {

            return;
        }

        String provider;

        if (hasFinePermission() &&
                locationManager.isProviderEnabled(
                        LocationManager.GPS_PROVIDER)) {

            provider = LocationManager.GPS_PROVIDER;

        } else if (locationManager.isProviderEnabled(
                LocationManager.NETWORK_PROVIDER)) {

            provider = LocationManager.NETWORK_PROVIDER;

        } else {

            Toast.makeText(requireContext(),
                    "Please enable location services",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        try {

            trackingLocation = true;

            locationManager.requestLocationUpdates(
                    provider,
                    1000L,
                    1f,
                    locationListener
            );

        } catch (SecurityException | IllegalArgumentException e) {

            trackingLocation = false;

            Toast.makeText(requireContext(),
                    "Cannot get your location",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void stopLocation() {

        if (locationManager != null && trackingLocation) {

            try {

                locationManager.removeUpdates(
                        locationListener);

            } catch (SecurityException ignored) {
            }
        }

        trackingLocation = false;
    }

    private void showMyLocation() {

        if (map == null || myLocation == null) {
            return;
        }

        if (myLocationMarker == null) {

            myLocationMarker = new Marker(map);

            GradientDrawable blueDot = new GradientDrawable();

            blueDot.setShape(GradientDrawable.OVAL);

            blueDot.setColor(
                    Color.parseColor("#4285F4"));

            blueDot.setStroke(dp(3), Color.WHITE);

            blueDot.setSize(dp(22), dp(22));

            myLocationMarker.setIcon(blueDot);

            myLocationMarker.setAnchor(
                    Marker.ANCHOR_CENTER,
                    Marker.ANCHOR_CENTER);

            myLocationMarker.setTitle("You are here");

            myLocationMarker.setPosition(myLocation);

            map.getOverlays().add(myLocationMarker);
        }

        myLocationMarker.setPosition(myLocation);

        myLocationMarker.setSnippet(
                hasFinePermission()
                        ? "Your current location"
                        : "Approximate location");

        map.invalidate();
    }

    private void showAllMarkers() {

        if (map == null || myLocation == null) {
            return;
        }

        MapView currentMap = map;

        currentMap.post(() -> {

            if (map != currentMap ||
                    myLocation == null ||
                    focusOnItem) {

                return;
            }

            ArrayList<GeoPoint> points = new ArrayList<>();

            for (Overlay overlay : map.getOverlays()) {

                if (overlay instanceof Marker) {

                    Marker marker = (Marker) overlay;

                    points.add(marker.getPosition());
                }
            }

            if (points.size() <= 1 ||
                    map.getWidth() == 0 ||
                    map.getHeight() == 0) {

                map.getController().setZoom(16.0);

                map.getController().animateTo(myLocation);

            } else {

                BoundingBox box =
                        BoundingBox.fromGeoPoints(points);

                int padding = Math.min(
                        dp(45),
                        Math.min(
                                map.getWidth(),
                                map.getHeight()) / 4);

                map.zoomToBoundingBox(
                        box,
                        false,
                        padding,
                        16.0,
                        null
                );
            }

            map.invalidate();
        });
    }

    private Marker createItemMarker(Cursor c) {

        long itemId = c.getLong(
                c.getColumnIndexOrThrow("id"));

        String name = c.getString(
                c.getColumnIndexOrThrow("name"));

        String description = c.getString(
                c.getColumnIndexOrThrow("description"));

        String type = c.getString(
                c.getColumnIndexOrThrow("type"));

        String status = c.getString(
                c.getColumnIndexOrThrow("status"));

        double latitude = c.getDouble(
                c.getColumnIndexOrThrow("latitude"));

        double longitude = c.getDouble(
                c.getColumnIndexOrThrow("longitude"));

        if (latitude == 0.0 && longitude == 0.0) {

            return null;
        }

        Marker marker = new Marker(map);

        marker.setPosition(
                new GeoPoint(latitude, longitude));

        marker.setTitle(name);

        marker.setSnippet(
                "RETURNED".equals(status)
                        ? "Successfully returned!"
                        : description);

        marker.setAnchor(
                Marker.ANCHOR_CENTER,
                Marker.ANCHOR_BOTTOM);

        Drawable icon = ContextCompat.getDrawable(
                requireContext(),
                org.osmdroid.library.R.drawable.marker_default);

        if (icon != null) {

            icon = icon.mutate();

            if ("LOST".equals(type)) {

                icon.setColorFilter(
                        Color.parseColor("#D63384"),
                        PorterDuff.Mode.SRC_IN);

            } else {

                icon.setColorFilter(
                        Color.parseColor("#398357"),
                        PorterDuff.Mode.SRC_IN);
            }

            marker.setIcon(icon);
        }

        marker.setOnMarkerClickListener((m, mapView) -> {

            if ("RETURNED".equals(status)) {

                m.showInfoWindow();

                return true;
            }

            HomeActivity activity =
                    (HomeActivity) requireActivity();

            if ("LOST".equals(type)) {

                activity.openLostItem(itemId);

            } else {

                activity.openFoundItem(itemId);
            }

            return true;
        });

        marker.setRelatedObject(itemId);

        map.getOverlays().add(marker);

        return marker;
    }

    public void refreshOnline() {
        if (isAdded() && map != null) {
            loadMarkers();
            if (focusOnItem && selectedItemMarker != null) showSelectedItem();
        }
    }

    private void loadMarkers() {

        for (Overlay overlay : map.getOverlays()) {

            if (overlay instanceof Marker) {

                ((Marker) overlay).closeInfoWindow();
            }
        }

        map.getOverlays().clear();

        myLocationMarker = null;
        selectedItemMarker = null;

        DatabaseHelper db =
                new DatabaseHelper(requireContext());

        Cursor c = db.getAllItems();

        while (c.moveToNext()) {

            long itemId = c.getLong(
                    c.getColumnIndexOrThrow("id"));

            Marker marker = createItemMarker(c);

            if (itemId == selectedItemId) {

                selectedItemMarker = marker;
            }
        }

        c.close();

        if (selectedItemId != -1 &&
                selectedItemMarker == null) {

            Cursor selectedCursor =
                    db.getItemById(selectedItemId);

            if (selectedCursor.moveToFirst()) {

                selectedItemMarker =
                        createItemMarker(selectedCursor);
            }

            selectedCursor.close();
        }

        db.close();

        showMyLocation();

        map.invalidate();
    }

    private void showSelectedItem() {

        if (map == null || selectedItemMarker == null) {

            Toast.makeText(requireContext(),
                    "Item location unavailable",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        MapView currentMap = map;

        Marker marker = selectedItemMarker;

        currentMap.post(() -> {

            if (map != currentMap ||
                    !focusOnItem ||
                    selectedItemMarker != marker) {

                return;
            }

            map.getController().setZoom(17.0);

            map.getController().setCenter(
                    marker.getPosition());

            marker.setPanToView(false);

            marker.showInfoWindow();

            map.invalidate();
        });
    }

    @Override
    public void onResume() {

        super.onResume();

        if (map != null) {

            map.onResume();

            loadMarkers();

            if (focusOnItem) {

                showSelectedItem();
            }

            if (hasLocationPermission()) {

                startLocation();
            }
        }
    }

    @Override
    public void onPause() {

        stopLocation();

        myLocation = null;

        if (map != null) {

            if (myLocationMarker != null) {

                myLocationMarker.closeInfoWindow();

                map.getOverlays().remove(myLocationMarker);

                myLocationMarker = null;
            }

            map.onPause();
        }

        super.onPause();
    }

    @Override
    public void onDestroyView() {

        stopLocation();

        if (map != null) {

            map.onDetach();

            map = null;
        }

        myLocationMarker = null;
        myLocation = null;
        selectedItemMarker = null;

        super.onDestroyView();
    }

    private int dp(int value) {

        return (int) (value *
                getResources().getDisplayMetrics().density);
    }
}