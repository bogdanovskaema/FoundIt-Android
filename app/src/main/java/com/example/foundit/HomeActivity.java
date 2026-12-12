package com.example.foundit;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.appcompat.widget.Toolbar;
import androidx.appcompat.app.AlertDialog;
import android.view.MenuItem;
import android.widget.Toast;
import android.os.Build;
import android.Manifest;
import android.content.pm.PackageManager;

import com.google.android.material.bottomnavigation.BottomNavigationView;

public class HomeActivity extends AppCompatActivity {

    private BottomNavigationView bottomNavigation;

    private long selectedItemId = -1;
    private long mapItemId = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.homeRoot), (v, insets) -> {

                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());

                    v.setPadding(
                            bars.left,
                            bars.top,
                            bars.right,
                            0);

                    return insets;
                });

        long userId = getSharedPreferences(
                "session", Context.MODE_PRIVATE)
                .getLong("user_id", -1);

        if (userId == -1) {

            Intent intent = new Intent(
                    this, LoginActivity.class);

            intent.setFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK |
                            Intent.FLAG_ACTIVITY_CLEAR_TASK);

            startActivity(intent);
            finish();

            return;
        }

        bottomNavigation =
                findViewById(R.id.bottomNavigation);

        Toolbar toolbar = findViewById(R.id.homeToolbar);
        toolbar.inflateMenu(R.menu.home_toolbar_menu);
        toolbar.setOnMenuItemClickListener(this::handleMenu);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !getPreferences(MODE_PRIVATE).getBoolean("asked_notifications", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("asked_notifications", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 40);
        }

        bottomNavigation.setOnItemSelectedListener(item ->
                showFragment(item.getItemId()));

        if (savedInstanceState == null) {

            long itemId = getIntent()
                    .getLongExtra("map_item_id", -1);

            if (itemId != -1) {

                openItemOnMap(itemId);

            } else {

                navigateTo(R.id.nav_home);
                if (getIntent().getBooleanExtra("verify_chat", false)) {
                    getIntent().removeExtra("verify_chat");
                    startActivity(new Intent(this, ChatActivity.class));
                }
            }
        }
    }

    private boolean handleMenu(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_home) navigateTo(R.id.nav_home);
        else if (id == R.id.menu_profile) startActivity(new Intent(this, ProfileActivity.class));
        else if (id == R.id.menu_chat) startActivity(new Intent(this, ChatActivity.class));
        else if (id == R.id.menu_lost) navigateTo(R.id.nav_lost);
        else if (id == R.id.menu_found) navigateTo(R.id.nav_found);
        else if (id == R.id.menu_map) navigateTo(R.id.nav_map);
        else if (id == R.id.menu_filter) {
            Fragment f = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
            if (f instanceof LostFragment) ((LostFragment) f).openFilters();
            else if (f instanceof FoundFragment) ((FoundFragment) f).openFilters();
            else new AlertDialog.Builder(this).setTitle("Search & Filter")
                .setItems(new String[]{"Lost Items", "Found Items"}, (d,w) -> {
                    navigateTo(w == 0 ? R.id.nav_lost : R.id.nav_found);
                    getSupportFragmentManager().executePendingTransactions();
                    Fragment target = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
                    if (target instanceof LostFragment) ((LostFragment) target).openFilters();
                    else if (target instanceof FoundFragment) ((FoundFragment) target).openFilters();
                }).show();
        } else if (id == R.id.menu_logout) {
            new AlertDialog.Builder(this).setTitle("Log out?").setNegativeButton("Cancel", null)
                .setPositiveButton("Log out", (d,w) -> FoundItApp.logout(this)).show();
        } else return false;
        return true;
    }

    public void refreshOnline() {
        Fragment f = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
        if (f instanceof HomeFragment) ((HomeFragment) f).refreshOnline();
        else if (f instanceof LostFragment) ((LostFragment) f).refreshOnline();
        else if (f instanceof FoundFragment) ((FoundFragment) f).refreshOnline();
        else if (f instanceof MapFragment) ((MapFragment) f).refreshOnline();
        refreshUnread();
    }

    public void refreshUnread() {
        Toolbar toolbar = findViewById(R.id.homeToolbar);
        MenuItem chat = toolbar.getMenu().findItem(R.id.menu_chat);
        int count = ChatUnread.total();
        if (chat != null) chat.setTitle(count == 0 ? "Chat" : "Chat (" + count + ")");
        Fragment f = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
        if (f instanceof HomeFragment) ((HomeFragment) f).refreshUnread();
    }

    @Override
    protected void onNewIntent(Intent intent) {

        super.onNewIntent(intent);
        setIntent(intent);

        long itemId = intent.getLongExtra(
                "map_item_id", -1);

        if (itemId != -1 && bottomNavigation != null) {

            openItemOnMap(itemId);
        }
    }

    private boolean showFragment(int navigationId) {

        Fragment selectedFragment;

        if (navigationId == R.id.nav_home) {

            selectedFragment = new HomeFragment();

        } else if (navigationId == R.id.nav_lost) {

            selectedFragment = new LostFragment();

            Bundle args = new Bundle();
            args.putLong("item_id", selectedItemId);
            selectedFragment.setArguments(args);

            selectedItemId = -1;

        } else if (navigationId == R.id.nav_found) {

            selectedFragment = new FoundFragment();

            Bundle args = new Bundle();
            args.putLong("item_id", selectedItemId);
            selectedFragment.setArguments(args);

            selectedItemId = -1;

        } else if (navigationId == R.id.nav_map) {

            selectedFragment = new MapFragment();

            Bundle args = new Bundle();
            args.putLong("map_item_id", mapItemId);
            selectedFragment.setArguments(args);

            mapItemId = -1;

        } else {

            return false;
        }

        getSupportFragmentManager()
                .beginTransaction()
                .replace(
                        R.id.fragmentContainer,
                        selectedFragment)
                .commit();

        return true;
    }

    private void navigateTo(int navigationId) {

        if (bottomNavigation.getSelectedItemId()
                == navigationId) {

            showFragment(navigationId);

        } else {

            bottomNavigation.setSelectedItemId(
                    navigationId);
        }
    }

    public void openLostItem(long itemId) {

        selectedItemId = itemId;

        navigateTo(R.id.nav_lost);
    }

    public void openFoundItem(long itemId) {

        selectedItemId = itemId;

        navigateTo(R.id.nav_found);
    }

    public void openItemOnMap(long itemId) {

        mapItemId = itemId;

        navigateTo(R.id.nav_map);
    }
}