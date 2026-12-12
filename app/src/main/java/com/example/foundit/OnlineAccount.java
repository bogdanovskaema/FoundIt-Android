package com.example.foundit;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.widget.EditText;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import com.google.firebase.auth.*;
import com.google.firebase.firestore.*;
import java.util.Locale;

public final class OnlineAccount {
    private static void error(Activity a, View b, Exception e) {
        b.setEnabled(true);
        Toast.makeText(a, e.getMessage() == null ? "Authentication failed" : e.getMessage(), Toast.LENGTH_LONG).show();
    }

    public static void login(Activity a, String identifier, String password, View button) {
        String email = identifier;
        String localName = null;
        boolean legacy = false;
        try (DatabaseHelper db = new DatabaseHelper(a)) {
            long id = db.findUser(identifier);
            if (id != -1) {
                try (Cursor c = db.getUserById(id)) {
                    if (c.moveToFirst()) { email = c.getString(1); localName = c.getString(0); }
                }
                legacy = db.loginUser(identifier, password) == id;
            }
        }
        if (!email.contains("@")) {
            Toast.makeText(a, "Use your email on a new device.", Toast.LENGTH_LONG).show();
            return;
        }
        final String address = email.trim().toLowerCase(Locale.ROOT);
        final String name = localName;
        final boolean migrate = legacy;
        FirebaseAuth auth = FirebaseAuth.getInstance();
        CloudItems.stop();
        ChatUnread.stop();
        auth.signOut();
        button.setEnabled(false);
        auth.signInWithEmailAndPassword(address, password)
            .addOnSuccessListener(a, result -> resolve(a, name, button))
            .addOnFailureListener(a, e -> {
                String code = e instanceof FirebaseAuthException ? ((FirebaseAuthException)e).getErrorCode() : "";
                boolean invalid = e instanceof FirebaseAuthInvalidCredentialsException || "ERROR_USER_NOT_FOUND".equals(code)
                        || "ERROR_INVALID_CREDENTIAL".equals(code) || "ERROR_INVALID_LOGIN_CREDENTIALS".equals(code);
                if (migrate && invalid) {
                    auth.createUserWithEmailAndPassword(address, password)
                        .addOnSuccessListener(a, r -> newAccount(a, name, button))
                        .addOnFailureListener(a, failure -> {
                            if (failure instanceof FirebaseAuthUserCollisionException) reset(a, address, button);
                            else error(a, button, failure);
                        });
                } else if (invalid) {
                    reset(a, address, button);
                } else error(a, button, e);
            });
    }

    public static void register(Activity a, String name, String email, String password, View button) {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        CloudItems.stop();
        ChatUnread.stop();
        auth.signOut();
        button.setEnabled(false);
        auth.createUserWithEmailAndPassword(email.trim().toLowerCase(Locale.ROOT), password)
            .addOnSuccessListener(a, result -> newAccount(a, name, button))
            .addOnFailureListener(a, e -> error(a, button, e));
    }

    private static void newAccount(Activity a, String name, View button) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { button.setEnabled(true); return; }
        user.sendEmailVerification().addOnFailureListener(a, e -> Toast.makeText(a, "Open Chat to resend verification.", Toast.LENGTH_LONG).show());
        openHome(a, name, button);
    }

    private static void resolve(Activity a, String localName, View button) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { button.setEnabled(true); return; }
        if (!user.isEmailVerified()) { chooseName(a, localName, button); return; }
        user.getIdToken(true).addOnSuccessListener(a, token -> FirebaseFirestore.getInstance()
            .collection("profiles").document(user.getUid()).get(Source.SERVER)
            .addOnSuccessListener(a, profile -> chooseName(a, profile.exists() ? profile.getString("username") : localName, button))
            .addOnFailureListener(a, e -> error(a, button, e)))
            .addOnFailureListener(a, e -> error(a, button, e));
    }

    private static void chooseName(Activity a, String name, View button) {
        if (name != null && !name.isEmpty()) { openHome(a, name, button); return; }
        EditText input = new EditText(a);
        input.setHint("Username");
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle("Choose your username")
            .setView(input).setNegativeButton("Cancel", (d,w) -> { FirebaseAuth.getInstance().signOut(); button.setEnabled(true); })
            .setPositiveButton("Continue", null).create();
        dialog.setOnCancelListener(d -> { FirebaseAuth.getInstance().signOut(); button.setEnabled(true); });
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (!validName(value)) { input.setError("Enter 1–80 characters without @ or /"); return; }
            dialog.dismiss(); openHome(a, value, button);
        }));
        dialog.show();
    }

    public static boolean validName(String name) {
        return !name.isEmpty() && name.length() <= 80 && !name.contains("@") && !name.contains("/");
    }

    private static void reset(Activity a, String email, View button) {
        button.setEnabled(true);
        new AlertDialog.Builder(a).setTitle("Cannot sign in")
            .setMessage("Check your password. If your account exists, you can reset its password by email.")
            .setNegativeButton("Cancel", null).setPositiveButton("Reset password", (d,w) ->
                FirebaseAuth.getInstance().sendPasswordResetEmail(email)
                    .addOnSuccessListener(a, r -> Toast.makeText(a, "Check your email for a reset link.", Toast.LENGTH_LONG).show())
                    .addOnFailureListener(a, e -> error(a, button, e))).show();
    }

    private static void openHome(Activity a, String name, View button) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || name == null) { button.setEnabled(true); return; }
        long id;
        try (DatabaseHelper db = new DatabaseHelper(a)) { id = db.saveOnlineUser(name, user.getEmail()); }
        if (id < 0) { FirebaseAuth.getInstance().signOut(); button.setEnabled(true); Toast.makeText(a, "Cannot save local profile", Toast.LENGTH_LONG).show(); return; }
        a.getSharedPreferences("session", Activity.MODE_PRIVATE).edit().putLong("user_id", id).apply();
        a.startActivity(new Intent(a, HomeActivity.class).putExtra("verify_chat", !user.isEmailVerified())
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        a.finish();
    }
}
