package com.example.foundit;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;

import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CloudItems {

    public interface Result {
        void done(String error);
    }

    private static final Handler main =
            new Handler(Looper.getMainLooper());

    private static final ExecutorService worker =
            Executors.newSingleThreadExecutor();

    private static ListenerRegistration listener;
    private static String listeningUid;
    private static long listeningLocalId = -1;
    private static volatile int generation;
    private static boolean migrating;

    static long localUser(Context context) {
        return context.getSharedPreferences(
                        "session", Context.MODE_PRIVATE)
                .getLong("user_id", -1);
    }

    static FirebaseUser verified(Context context) {

        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();

        long id = localUser(context);

        if (u == null || !u.isEmailVerified()
                || id < 0 || u.getEmail() == null) return null;

        try (DatabaseHelper db = new DatabaseHelper(context);
             Cursor c = db.getUserById(id)) {

            return c.moveToFirst()
                    && u.getEmail().equalsIgnoreCase(c.getString(1))
                    ? u : null;
        }
    }

    static void start(Context context) {

        Context app = context.getApplicationContext();

        FirebaseUser u = verified(app);

        if (u == null) {
            stop();
            return;
        }

        long localId = localUser(app);

        if (listener != null
                && u.getUid().equals(listeningUid)
                && localId == listeningLocalId) return;

        stop();

        listeningUid = u.getUid();
        listeningLocalId = localId;

        final String uid = listeningUid;
        final int version = generation;

        listener = FirebaseFirestore.getInstance()
                .collection("items")
                .addSnapshotListener(
                        MetadataChanges.INCLUDE, (snapshot, error) -> {

                            if (version != generation) return;

                            if (error != null) {
                                FoundItApp.toast(
                                        "Online posts: " + error.getMessage());
                                return;
                            }

                            if (snapshot == null
                                    || snapshot.getMetadata().isFromCache()
                                    || snapshot.getMetadata().hasPendingWrites()) return;

                            List<DocumentSnapshot> documents =
                                    snapshot.getDocuments();

                            worker.execute(() -> {

                                try {
                                    if (version != generation) return;

                                    sync(app, documents, uid, localId, version);

                                    main.post(() -> {
                                        if (version == generation) {
                                            FoundItApp.changed();
                                        }
                                    });

                                } catch (Exception e) {

                                    main.post(() -> FoundItApp.toast(
                                            "Cannot update posts: " + e.getMessage()));
                                }
                            });
                        });
    }

    static void stop() {

        generation++;

        if (listener != null) listener.remove();

        listener = null;
        listeningUid = null;
        listeningLocalId = -1;
    }

    static void clear(Context context) {

        stop();

        Context app = context.getApplicationContext();

        try (DatabaseHelper db = new DatabaseHelper(app)) {
            db.db.delete("items", "remote_id IS NOT NULL", null);
        }

        worker.execute(() -> {

            File[] images = new File(
                    app.getCacheDir(), "online_items").listFiles();

            if (images != null) {
                for (File image : images) image.delete();
            }
        });
    }

    private static String str(DocumentSnapshot d, String key) {

        String s = d.getString(key);

        return s == null ? "" : s;
    }

    private static void sync(Context app,
                             List<DocumentSnapshot> docs,
                             String uid,
                             long localId,
                             int version) throws IOException {

        if (version != generation) return;

        HashSet<String> ids = new HashSet<>();

        try (DatabaseHelper db = new DatabaseHelper(app)) {

            db.db.beginTransaction();

            try {

                for (DocumentSnapshot d : docs) {

                    if (version != generation) return;

                    String id = d.getId();

                    ids.add(id);

                    ContentValues v = new ContentValues();

                    v.put("remote_id", id);
                    v.put("owner_uid", str(d, "ownerUid"));

                    v.put("user_id",
                            uid.equals(str(d, "ownerUid"))
                                    ? localId : -1L);

                    for (String field : new String[]{
                            "name", "description", "type",
                            "location", "date", "phone",
                            "category", "status"
                    }) {
                        v.put(field, str(d, field));
                    }

                    Double lat = d.getDouble("latitude");
                    Double lon = d.getDouble("longitude");

                    v.put("latitude", lat == null ? 0 : lat);
                    v.put("longitude", lon == null ? 0 : lon);

                    Long created = d.getLong("created_at");

                    v.put("created_at", created == null ? 0 : created);

                    String email = str(d, "contactEmail");

                    v.put("contact_email", email);
                    v.put("show_email", email.isEmpty() ? 0 : 1);

                    v.put("image_uri", cacheImage(app, d));

                    if (db.db.update(
                            "items", v, "remote_id = ?",
                            new String[]{id}) == 0) {

                        db.db.insertOrThrow("items", null, v);
                    }
                }

                try (Cursor c = db.db.rawQuery(
                        "SELECT remote_id FROM items WHERE remote_id IS NOT NULL",
                        null)) {

                    ArrayList<String> remove = new ArrayList<>();

                    while (c.moveToNext()) {
                        if (!ids.contains(c.getString(0))) {
                            remove.add(c.getString(0));
                        }
                    }

                    for (String id : remove) {
                        db.db.delete(
                                "items", "remote_id = ?",
                                new String[]{id});
                    }
                }

                if (version == generation) {
                    db.db.setTransactionSuccessful();
                }

            } finally {
                db.db.endTransaction();
            }
        }
    }

    private static String cacheImage(
            Context app, DocumentSnapshot d) throws IOException {

        Blob blob = d.getBlob("photo");

        if (blob == null || blob.toBytes().length == 0) return "";

        File dir = new File(app.getCacheDir(), "online_items");
        dir.mkdirs();

        byte[] bytes = blob.toBytes();

        String hash = UUID.nameUUIDFromBytes(bytes).toString();

        String prefix = Uri.encode(d.getId()) + "_";

        File file = new File(dir, prefix + hash + ".jpg");

        if (!file.exists() || file.length() != bytes.length) {

            try (FileOutputStream output = new FileOutputStream(file)) {
                output.write(bytes);
            }
        }

        return Uri.fromFile(file).toString();
    }

    private static byte[] compress(
            Context context, String uri) throws IOException {

        if (uri == null || uri.isEmpty()) return new byte[0];

        Uri source = Uri.parse(uri);

        BitmapFactory.Options options = new BitmapFactory.Options();

        options.inJustDecodeBounds = true;

        try (InputStream stream =
                     context.getContentResolver().openInputStream(source)) {

            BitmapFactory.decodeStream(stream, null, options);
        }

        if (options.outWidth <= 0 || options.outHeight <= 0) {
            throw new IOException("Cannot read photo");
        }

        int sample = 1;

        while (Math.max(options.outWidth, options.outHeight)
                / sample > 1400) {

            sample *= 2;
        }

        options.inJustDecodeBounds = false;
        options.inSampleSize = sample;

        Bitmap bitmap;

        try (InputStream stream =
                     context.getContentResolver().openInputStream(source)) {

            bitmap = BitmapFactory.decodeStream(stream, null, options);
        }

        if (bitmap == null) {
            throw new IOException("Cannot decode photo");
        }

        float scale = Math.min(
                1f, 720f / Math.max(bitmap.getWidth(), bitmap.getHeight()));

        if (scale < 1f) {

            Bitmap small = Bitmap.createScaledBitmap(
                    bitmap,
                    Math.max(1, (int) (bitmap.getWidth() * scale)),
                    Math.max(1, (int) (bitmap.getHeight() * scale)),
                    true);

            if (small != bitmap) bitmap.recycle();

            bitmap = small;
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        for (int quality = 85; quality >= 20; quality -= 10) {

            output.reset();

            bitmap.compress(
                    Bitmap.CompressFormat.JPEG, quality, output);

            if (output.size() <= 180000) break;
        }

        bitmap.recycle();

        if (output.size() > 180000) {
            throw new IOException(
                    "Photo too large; choose a smaller image");
        }

        return output.toByteArray();
    }

    private static Map<String, Object> data(
            FirebaseUser u, String name, String description,
            String type, String location, double lat, double lon,
            String date, String phone, String category,
            boolean email, String status, long created) {

        Map<String, Object> d = new HashMap<>();

        d.put("ownerUid", u.getUid());
        d.put("name", name);
        d.put("description", description);
        d.put("type", type);
        d.put("location", location);
        d.put("latitude", lat);
        d.put("longitude", lon);
        d.put("date", date);
        d.put("phone", phone == null ? "" : phone);
        d.put("category", category);
        d.put("status", status);
        d.put("created_at", created);

        d.put("contactEmail",
                email ? u.getEmail().toLowerCase(Locale.ROOT) : "");

        return d;
    }

    public static void publish(
            Context context, String name, String description,
            String type, String location, double lat, double lon,
            String date, String uri, String phone,
            String category, boolean email, Result result) {

        Context app = context.getApplicationContext();

        FirebaseUser u = verified(app);

        if (u == null) {
            result.done("Open Chat and verify your email first.");
            return;
        }

        if (name.length() > 200
                || description.length() > 3000
                || location.length() > 500
                || (phone != null && phone.length() > 80)) {

            result.done("Please shorten the item details.");
            return;
        }

        Map<String, Object> d = data(
                u, name, description, type, location, lat, lon,
                date, phone, category, email,
                "ACTIVE", System.currentTimeMillis());

        worker.execute(() -> {

            try {
                d.put("photo", Blob.fromBytes(compress(app, uri)));

                main.post(() -> {

                    FirebaseUser current = verified(app);

                    if (current == null
                            || !u.getUid().equals(current.getUid())) {

                        result.done("Account changed");
                        return;
                    }

                    FirebaseFirestore.getInstance()
                            .collection("items")
                            .document()
                            .set(d)
                            .addOnSuccessListener(v -> result.done(null))
                            .addOnFailureListener(e ->
                                    result.done(e.getMessage()));
                });

            } catch (Exception e) {

                main.post(() -> result.done(e.getMessage()));
            }
        });
    }

    public static void edit(
            Context context, long id, String name,
            String description, String location,
            double latitude, double longitude,
            String date, String phone, String category,
            boolean email, String newPhoto, Result result) {

        Context app = context.getApplicationContext();

        FirebaseUser user = verified(app);

        if (user == null) {
            result.done("Verify your email first.");
            return;
        }

        String remote;

        try (DatabaseHelper db = new DatabaseHelper(app);
             Cursor c = db.getItemById(id)) {

            if (!c.moveToFirst()
                    || !user.getUid().equals(c.getString(
                    c.getColumnIndexOrThrow("owner_uid")))) {

                result.done("Only the author can edit this item.");
                return;
            }

            remote = c.getString(
                    c.getColumnIndexOrThrow("remote_id"));
        }

        if (remote == null) {
            result.done("Upload the item first.");
            return;
        }

        if (name.isEmpty() || name.length() > 200
                || description.length() > 3000
                || location.isEmpty() || location.length() > 500
                || phone.length() > 80 || date.length() > 30
                || category.length() > 100) {

            result.done(
                    "Please check the item details and shorten long fields.");

            return;
        }

        Map<String, Object> changes = new HashMap<>();

        changes.put("name", name);
        changes.put("description", description);
        changes.put("location", location);
        changes.put("latitude", latitude);
        changes.put("longitude", longitude);
        changes.put("date", date);
        changes.put("phone", phone);
        changes.put("category", category);

        changes.put("contactEmail",
                email ? user.getEmail().toLowerCase(Locale.ROOT) : "");

        worker.execute(() -> {

            try {
                if (newPhoto != null) {

                    changes.put(
                            "photo", Blob.fromBytes(compress(app, newPhoto)));
                }

                main.post(() -> {

                    FirebaseUser current = verified(app);

                    if (current == null
                            || !user.getUid().equals(current.getUid())) {

                        result.done("Account changed");
                        return;
                    }

                    FirebaseFirestore.getInstance()
                            .collection("items")
                            .document(remote)
                            .update(changes)
                            .addOnSuccessListener(v -> result.done(null))
                            .addOnFailureListener(e ->
                                    result.done(e.getMessage()));
                });

            } catch (Exception e) {

                main.post(() -> result.done(e.getMessage()));
            }
        });
    }

    public static void change(
            Context context, long id, boolean delete, Result result) {

        FirebaseUser user = verified(context);

        if (user == null) {
            result.done("Verify your email first.");
            return;
        }

        String remote;

        try (DatabaseHelper db = new DatabaseHelper(context);
             Cursor c = db.getItemById(id)) {

            if (!c.moveToFirst()
                    || !user.getUid().equals(c.getString(
                    c.getColumnIndexOrThrow("owner_uid")))) {

                result.done("Only the author can change this item.");
                return;
            }

            remote = c.getString(
                    c.getColumnIndexOrThrow("remote_id"));
        }

        DocumentReference ref = FirebaseFirestore.getInstance()
                .collection("items").document(remote);

        (delete ? ref.delete() : ref.update("status", "RETURNED"))
                .addOnSuccessListener(v -> result.done(null))
                .addOnFailureListener(e -> result.done(e.getMessage()));
    }

    public static void share(Context context, long id) {

        try (DatabaseHelper db = new DatabaseHelper(context);
             Cursor c = db.getItemById(id)) {

            if (!c.moveToFirst()) return;

            String remote = c.getString(
                    c.getColumnIndexOrThrow("remote_id"));

            if (remote == null) return;

            String name = c.getString(
                    c.getColumnIndexOrThrow("name"));

            String type = c.getString(
                    c.getColumnIndexOrThrow("type"));

            String location = c.getString(
                    c.getColumnIndexOrThrow("location"));

            Intent intent = new Intent(context, ChatActivity.class);

            intent.putExtra("share_item", remote);

            intent.putExtra("share_text",
                    type + ": " + name + "\nLocation: " + location);

            context.startActivity(intent);
        }
    }

    public static void openShared(Context context, String remote) {

        try (DatabaseHelper db = new DatabaseHelper(context)) {

            long id = db.localId(remote);

            if (id < 0) {

                Toast.makeText(context,
                        "Item unavailable or still loading",
                        Toast.LENGTH_SHORT).show();

                return;
            }

            context.startActivity(
                    new Intent(context, DetailsActivity.class)
                            .putExtra("item_id", id));
        }
    }

    static void offerMigration(HomeActivity activity) {

        FirebaseUser user = verified(activity);

        if (user == null || migrating || activity.isFinishing()) return;

        long local = localUser(activity);

        if (activity.getPreferences(Context.MODE_PRIVATE)
                .getBoolean("legacy_prompt_" + user.getUid(), false)) return;

        int count;

        try (DatabaseHelper db = new DatabaseHelper(activity);
             Cursor c = db.db.rawQuery(
                     "SELECT COUNT(*) FROM items WHERE remote_id IS NULL AND user_id = ? AND legacy_uploaded = 0",
                     new String[]{String.valueOf(local)})) {

            count = c.moveToFirst() ? c.getInt(0) : 0;
        }

        if (count == 0) return;

        activity.getPreferences(Context.MODE_PRIVATE)
                .edit()
                .putBoolean("legacy_prompt_" + user.getUid(), true)
                .apply();

        new AlertDialog.Builder(activity)
                .setTitle("Upload existing posts?")
                .setMessage("Upload your " + count
                        + " previous local posts, including their selected contact details and photos, so other verified users can see them? The originals remain on this device.")
                .setNegativeButton("Later", (d, w) ->
                        activity.getPreferences(Context.MODE_PRIVATE)
                                .edit()
                                .remove("legacy_prompt_" + user.getUid())
                                .apply())
                .setOnCancelListener(d ->
                        activity.getPreferences(Context.MODE_PRIVATE)
                                .edit()
                                .remove("legacy_prompt_" + user.getUid())
                                .apply())
                .setPositiveButton("Upload", (d, w) ->
                        migrate(activity, user, local))
                .show();
    }

    private static void migrate(
            HomeActivity activity, FirebaseUser user, long local) {

        migrating = true;

        Context app = activity.getApplicationContext();

        worker.execute(() -> {

            ArrayList<Map<String, Object>> rows = new ArrayList<>();
            ArrayList<Long> ids = new ArrayList<>();
            ArrayList<String> keys = new ArrayList<>();

            int failed = 0;

            try (DatabaseHelper db = new DatabaseHelper(app);
                 Cursor c = db.db.rawQuery(
                         "SELECT * FROM items WHERE remote_id IS NULL AND user_id = ? AND legacy_uploaded = 0",
                         new String[]{String.valueOf(local)})) {

                while (c.moveToNext()) {

                    long id = c.getLong(c.getColumnIndexOrThrow("id"));

                    String key = c.getString(
                            c.getColumnIndexOrThrow("legacy_key"));

                    if (key == null) {

                        key = UUID.randomUUID().toString();

                        ContentValues v = new ContentValues();

                        v.put("legacy_key", key);

                        db.db.update(
                                "items", v, "id = ?",
                                new String[]{String.valueOf(id)});
                    }

                    try {
                        long created = c.getLong(
                                c.getColumnIndexOrThrow("created_at"));

                        if (created <= 0
                                || created > System.currentTimeMillis()) {

                            created = System.currentTimeMillis();
                        }

                        Map<String, Object> row = data(
                                user,
                                value(c, "name"),
                                value(c, "description"),
                                value(c, "type"),
                                value(c, "location"),
                                c.getDouble(c.getColumnIndexOrThrow("latitude")),
                                c.getDouble(c.getColumnIndexOrThrow("longitude")),
                                value(c, "date"),
                                value(c, "phone"),
                                value(c, "category"),
                                c.getInt(c.getColumnIndexOrThrow("show_email")) == 1,
                                "RETURNED".equals(value(c, "status"))
                                        ? "RETURNED" : "ACTIVE",
                                created);

                        row.put("photo", Blob.fromBytes(
                                compress(app, value(c, "image_uri"))));

                        rows.add(row);
                        ids.add(id);
                        keys.add(key);

                    } catch (Exception e) {
                        failed++;
                    }
                }

            } catch (Exception e) {
                failed++;
            }

            final int errors = failed;

            main.post(() ->
                    uploadLegacy(
                            activity, user, rows, ids, keys, 0, errors));
        });
    }

    private static String value(Cursor c, String name) {

        String s = c.getString(c.getColumnIndexOrThrow(name));

        return s == null ? "" : s;
    }

    private static void uploadLegacy(
            HomeActivity a, FirebaseUser user,
            List<Map<String, Object>> rows,
            List<Long> ids, List<String> keys, int i, int errors) {

        FirebaseUser current = verified(a);

        if (current == null
                || !user.getUid().equals(current.getUid())
                || i >= rows.size()) {

            migrating = false;

            a.getPreferences(Context.MODE_PRIVATE)
                    .edit()
                    .remove("legacy_prompt_" + user.getUid())
                    .apply();

            if (current != null
                    && user.getUid().equals(current.getUid())) {

                FoundItApp.toast(errors == 0
                        ? "Previous posts uploaded"
                        : "Some previous posts could not be uploaded. Originals preserved.");
            }

            return;
        }

        DocumentReference ref = FirebaseFirestore.getInstance()
                .collection("items")
                .document(user.getUid() + "_" + keys.get(i));

        FirebaseFirestore.getInstance()
                .runTransaction(t -> {

                    if (!t.get(ref).exists()) {
                        t.set(ref, rows.get(i));
                    }

                    return null;

                }).addOnSuccessListener(v -> {

                    try (DatabaseHelper db = new DatabaseHelper(a)) {

                        ContentValues values = new ContentValues();

                        values.put("legacy_uploaded", 1);

                        db.db.update(
                                "items", values,
                                "id = ? AND remote_id IS NULL",
                                new String[]{String.valueOf(ids.get(i))});
                    }

                    uploadLegacy(
                            a, user, rows, ids, keys, i + 1, errors);

                }).addOnFailureListener(e ->
                        uploadLegacy(
                                a, user, rows, ids, keys, i + 1, errors + 1));
    }
}