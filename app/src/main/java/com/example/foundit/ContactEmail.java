package com.example.foundit;

import android.content.Context;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class ContactEmail {

    public static void bind(View root, long itemId,
                            int emailViewId, int buttonId) {

        Context context = root.getContext();

        TextView emailView =
                root.findViewById(emailViewId);

        Button emailButton =
                root.findViewById(buttonId);

        String email;

        try (DatabaseHelper db =
                     new DatabaseHelper(context)) {

            email = db.getContactEmail(itemId);
        }

        emailButton.setOnClickListener(null);

        if (email == null || email.isEmpty()) {

            emailView.setText("");
            emailView.setVisibility(View.GONE);
            emailButton.setVisibility(View.GONE);

            return;
        }

        emailView.setText("Email: " + email);

        emailView.setVisibility(View.VISIBLE);
        emailButton.setVisibility(View.VISIBLE);

        emailButton.setOnClickListener(v -> {

            Intent intent = new Intent(
                    Intent.ACTION_SENDTO,
                    Uri.fromParts("mailto", email, null));

            try {

                context.startActivity(intent);

            } catch (ActivityNotFoundException e) {

                Toast.makeText(context,
                        "No email app available!",
                        Toast.LENGTH_SHORT).show();
            }
        });
    }
}