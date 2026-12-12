package com.example.foundit;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;

public class HomeFragment extends Fragment {

    private MaterialButton profileButton;
    private MaterialButton chatButton;
    private MaterialButton latestButton;
    private MaterialButton successButton;

    private LinearLayout latestSection;
    private LinearLayout successSection;
    private LinearLayout returnedItemsContainer;

    private RecyclerView recyclerLatestItems;

    private TextView noLatestItems;
    private TextView totalReturnedCount;

    private int selectedSection = 2;

    @Override
    public View onCreateView(LayoutInflater inflater,
                             ViewGroup container,
                             Bundle savedInstanceState) {

        View view = inflater.inflate(
                R.layout.fragment_home, container, false);

        profileButton =
                view.findViewById(R.id.homeProfileButton);

        chatButton =
                view.findViewById(R.id.homeChatButton);

        latestButton =
                view.findViewById(R.id.homeLatestButton);

        successButton =
                view.findViewById(R.id.homeSuccessButton);

        latestSection =
                view.findViewById(R.id.latestSection);

        successSection =
                view.findViewById(R.id.successSection);

        returnedItemsContainer =
                view.findViewById(R.id.returnedItemsContainer);

        totalReturnedCount =
                view.findViewById(R.id.totalReturnedCount);

        noLatestItems =
                view.findViewById(R.id.noLatestItems);

        recyclerLatestItems =
                view.findViewById(R.id.recyclerLatestItems);

        recyclerLatestItems.setLayoutManager(
                new LinearLayoutManager(requireContext()));

        recyclerLatestItems.setNestedScrollingEnabled(false);

        if (savedInstanceState != null) {

            selectedSection =
                    savedInstanceState.getInt(
                            "selected_section", 2);
        }

        profileButton.setOnClickListener(v -> {

            Intent intent = new Intent(
                    requireContext(), ProfileActivity.class);

            startActivity(intent);
        });

        chatButton.setOnClickListener(v -> {

            Intent intent = new Intent(
                    requireContext(), ChatActivity.class);

            startActivity(intent);
        });

        latestButton.setOnClickListener(v -> {

            if (selectedSection == 1) {

                selectedSection = 0;

            } else {

                selectedSection = 1;
            }

            showSelectedSection();
        });

        successButton.setOnClickListener(v -> {

            if (selectedSection == 2) {

                selectedSection = 0;

            } else {

                selectedSection = 2;
            }

            showSelectedSection();
        });

        updateSectionVisibility();
        refreshUnread();

        return view;
    }

    @Override
    public void onResume() {

        super.onResume();

        if (getView() != null) {

            showSelectedSection();
        }
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {

        super.onSaveInstanceState(outState);

        outState.putInt(
                "selected_section", selectedSection);
    }

    private void updateSectionVisibility() {

        latestSection.setVisibility(
                selectedSection == 1
                        ? View.VISIBLE : View.GONE);

        successSection.setVisibility(
                selectedSection == 2
                        ? View.VISIBLE : View.GONE);

        styleButton(profileButton, false);

        styleButton(chatButton, false);

        styleButton(latestButton,
                selectedSection == 1);

        styleButton(successButton,
                selectedSection == 2);
    }

    public void refreshUnread() {
        if (chatButton != null) {
            int count = ChatUnread.total();
            chatButton.setText(count == 0 ? "Chat" : "Chat (" + count + ")");
        }
    }

    public void refreshOnline() {
        if (isAdded() && getView() != null) showSelectedSection();
    }

    private void showSelectedSection() {

        updateSectionVisibility();

        if (selectedSection == 1) {

            loadLatestItems();

        } else if (selectedSection == 2) {

            loadReturnedItems();
        }
    }

    private void styleButton(MaterialButton button,
                             boolean selected) {

        int pink = Color.parseColor("#D63384");

        int light = Color.parseColor("#FFF9FC");

        int backgroundColor = selected ? pink : light;

        int textColor = selected ? Color.WHITE : pink;

        button.setBackgroundTintList(
                ColorStateList.valueOf(backgroundColor));

        button.setTextColor(textColor);

        button.setIconTint(
                ColorStateList.valueOf(textColor));

        button.setStrokeColor(
                ColorStateList.valueOf(pink));
    }

    private void loadLatestItems() {

        ArrayList<Item> items = new ArrayList<>();

        long userId = requireContext()
                .getSharedPreferences(
                        "session", Context.MODE_PRIVATE)
                .getLong("user_id", -1);

        try (DatabaseHelper db =
                     new DatabaseHelper(requireContext());

             Cursor c = db.getLatestItems()) {

            while (c.moveToNext()) {

                long id = c.getLong(
                        c.getColumnIndexOrThrow("id"));

                long ownerId = c.getLong(
                        c.getColumnIndexOrThrow("user_id"));

                String name = c.getString(
                        c.getColumnIndexOrThrow("name"));

                String description = c.getString(
                        c.getColumnIndexOrThrow("description"));

                String type = c.getString(
                        c.getColumnIndexOrThrow("type"));

                String location = c.getString(
                        c.getColumnIndexOrThrow("location"));

                String photo = c.getString(
                        c.getColumnIndexOrThrow("image_uri"));

                String phone = c.getString(
                        c.getColumnIndexOrThrow("phone"));

                items.add(new Item(
                        id,
                        ownerId,
                        name,
                        description,
                        type,
                        location,
                        photo,
                        phone
                ));
            }
        }

        ItemAdapter adapter = new ItemAdapter(
                requireContext(),
                items,
                userId,
                -1
        );

        adapter.registerAdapterDataObserver(
                new RecyclerView.AdapterDataObserver() {

                    @Override
                    public void onChanged() {

                        updateLatestVisibility(
                                adapter.getItemCount());
                    }

                    @Override
                    public void onItemRangeRemoved(
                            int positionStart,
                            int itemCount) {

                        updateLatestVisibility(
                                adapter.getItemCount());
                    }
                });

        recyclerLatestItems.setAdapter(adapter);

        updateLatestVisibility(items.size());
    }

    private void updateLatestVisibility(int count) {

        noLatestItems.setVisibility(
                count == 0
                        ? View.VISIBLE : View.GONE);

        recyclerLatestItems.setVisibility(
                count == 0
                        ? View.GONE : View.VISIBLE);
    }

    private void loadReturnedItems() {

        returnedItemsContainer.removeAllViews();

        try (DatabaseHelper db =
                     new DatabaseHelper(requireContext());

             Cursor c = db.getReturnedItems()) {

            totalReturnedCount.setText(
                    db.getReturnedCount() +
                            " successfully returned items");

            while (c.moveToNext()) {

                String name = c.getString(
                        c.getColumnIndexOrThrow("name"));

                String description = c.getString(
                        c.getColumnIndexOrThrow("description"));

                String location = c.getString(
                        c.getColumnIndexOrThrow("location"));

                String photo = c.getString(
                        c.getColumnIndexOrThrow("image_uri"));

                addReturnedCard(
                        name,
                        description,
                        location,
                        photo);
            }
        }

        if (returnedItemsContainer.getChildCount() == 0) {

            TextView emptyText = createText(
                    "No success stories yet. Every returned item makes a difference!",
                    16, "#94536F", false);

            returnedItemsContainer.addView(emptyText);
        }
    }

    private void addReturnedCard(String name,
                                 String description,
                                 String location,
                                 String photo) {

        MaterialCardView card =
                new MaterialCardView(requireContext());

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);

        params.bottomMargin = dp(18);

        card.setLayoutParams(params);

        card.setRadius(dp(24));

        card.setCardElevation(dp(3));

        card.setCardBackgroundColor(
                Color.parseColor("#FFF9FC"));

        LinearLayout content =
                new LinearLayout(requireContext());

        content.setOrientation(LinearLayout.VERTICAL);

        if (photo != null && !photo.isEmpty()) {

            ImageView image =
                    new ImageView(requireContext());

            image.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            dp(200)));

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
                new LinearLayout(requireContext());

        details.setOrientation(LinearLayout.VERTICAL);

        details.setPadding(
                dp(20), dp(16),
                dp(20), dp(18));

        details.addView(createText(
                name, 25, "#D63384", true));

        details.addView(createText(
                "Successfully returned! ♡",
                17, "#398357", true));

        if (description != null &&
                !description.isEmpty()) {

            details.addView(createText(
                    description,
                    16, "#94536F", false));
        }

        if (location != null &&
                !location.isEmpty()) {

            details.addView(createText(
                    "Location: " + location,
                    15, "#94536F", false));
        }

        details.addView(createText(
                "Reunited with its owner!",
                16, "#398357", false));

        content.addView(details);

        card.addView(content);

        returnedItemsContainer.addView(card);
    }

    private TextView createText(String text,
                                int size,
                                String color,
                                boolean bold) {

        TextView textView =
                new TextView(requireContext());

        textView.setText(text);

        textView.setTextSize(size);

        textView.setTextColor(
                Color.parseColor(color));

        textView.setTypeface(
                Typeface.SERIF,
                bold ? Typeface.BOLD : Typeface.NORMAL);

        textView.setPadding(
                0, dp(5), 0, dp(5));

        return textView;
    }

    private int dp(int value) {

        return (int) (value *
                getResources().getDisplayMetrics().density);
    }
}