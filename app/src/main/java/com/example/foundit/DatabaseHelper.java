package com.example.foundit;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;

public class DatabaseHelper implements AutoCloseable {

    SQLiteDatabase db;

    public static final long USERNAME_EXISTS = -2;
    public static final long EMAIL_EXISTS = -3;

    public DatabaseHelper(Context context) {

        db = context.openOrCreateDatabase(
                "foundit_demo.db", Context.MODE_PRIVATE, null);

        db.execSQL("CREATE TABLE IF NOT EXISTS users (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "username TEXT NOT NULL, " +
                "email TEXT NOT NULL UNIQUE COLLATE NOCASE, " +
                "password TEXT NOT NULL, " +
                "profile_image_uri TEXT);");

        db.execSQL("CREATE TABLE IF NOT EXISTS items (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "user_id INTEGER NOT NULL, " +
                "name TEXT NOT NULL, " +
                "description TEXT, " +
                "type TEXT NOT NULL CHECK(type IN ('LOST', 'FOUND')), " +
                "location TEXT NOT NULL, " +
                "latitude REAL NOT NULL, " +
                "longitude REAL NOT NULL, " +
                "date TEXT, " +
                "image_uri TEXT, " +
                "phone TEXT, " +
                "FOREIGN KEY(user_id) REFERENCES users(id));");

        if (!hasColumn("users", "profile_image_uri")) {
            db.execSQL(
                    "ALTER TABLE users ADD COLUMN profile_image_uri TEXT");
        }

        if (!hasColumn("items", "phone")) {
            db.execSQL(
                    "ALTER TABLE items ADD COLUMN phone TEXT");
        }

        if (!hasColumn("items", "status")) {

            db.execSQL(
                    "ALTER TABLE items ADD COLUMN status TEXT DEFAULT 'ACTIVE'");

            db.execSQL("UPDATE items SET status = 'RETURNED', " +
                    "type = 'LOST' WHERE type = 'FOUND'");
        }

        if (!hasColumn("items", "category")) {
            db.execSQL(
                    "ALTER TABLE items ADD COLUMN category TEXT DEFAULT 'Other'");
        }

        if (!hasColumn("items", "created_at")) {
            db.execSQL(
                    "ALTER TABLE items ADD COLUMN created_at INTEGER DEFAULT 0");
        }

        if (!hasColumn("items", "show_email")) {
            db.execSQL(
                    "ALTER TABLE items ADD COLUMN show_email INTEGER NOT NULL DEFAULT 0");
        }
        if (!hasColumn("items", "remote_id"))
            db.execSQL("ALTER TABLE items ADD COLUMN remote_id TEXT");
        if (!hasColumn("items", "owner_uid"))
            db.execSQL("ALTER TABLE items ADD COLUMN owner_uid TEXT");
        if (!hasColumn("items", "contact_email"))
            db.execSQL("ALTER TABLE items ADD COLUMN contact_email TEXT");
        if (!hasColumn("items", "legacy_key"))
            db.execSQL("ALTER TABLE items ADD COLUMN legacy_key TEXT");
        if (!hasColumn("items", "legacy_uploaded"))
            db.execSQL("ALTER TABLE items ADD COLUMN legacy_uploaded INTEGER DEFAULT 0");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS remote_item_id ON items(remote_id)");
        db.execSQL("CREATE VIEW IF NOT EXISTS online_items AS SELECT * FROM items WHERE remote_id IS NOT NULL");

    }

    private boolean hasColumn(String table, String column) {

        try (Cursor c = db.rawQuery(
                "PRAGMA table_info(" + table + ")", null)) {

            while (c.moveToNext()) {

                if (column.equals(c.getString(1))) {
                    return true;
                }
            }
        }

        return false;
    }

    public boolean usernameExists(String username) {

        try (Cursor c = db.rawQuery(
                "SELECT id FROM users WHERE username = ? COLLATE NOCASE",
                new String[]{username})) {

            return c.moveToFirst();
        }
    }

    public boolean emailExists(String email) {

        try (Cursor c = db.rawQuery(
                "SELECT id FROM users WHERE email = ? COLLATE NOCASE",
                new String[]{email})) {

            return c.moveToFirst();
        }
    }

    public long registerUser(String username, String email,
                             String password) {

        db.beginTransaction();

        try {

            if (usernameExists(username)) {
                return USERNAME_EXISTS;
            }

            if (emailExists(email)) {
                return EMAIL_EXISTS;
            }

            ContentValues values = new ContentValues();

            values.put("username", username);
            values.put("email", email);
            values.put("password", password);

            long id = db.insert("users", null, values);

            if (id != -1) {
                db.setTransactionSuccessful();
            }

            return id;

        } finally {

            db.endTransaction();
        }
    }

    public long loginUser(String identifier, String password) {

        try (Cursor c = db.rawQuery(
                "SELECT id, password FROM users " +
                        "WHERE email = ? COLLATE NOCASE",
                new String[]{identifier})) {

            if (c.moveToFirst()) {

                if (password.equals(c.getString(1))) {
                    return c.getLong(0);
                }

                return -1;
            }
        }

        try (Cursor c = db.rawQuery(
                "SELECT id, password FROM users " +
                        "WHERE username = ? COLLATE NOCASE LIMIT 2",
                new String[]{identifier})) {

            if (c.moveToFirst()) {

                long id = c.getLong(0);
                String savedPassword = c.getString(1);

                if (c.moveToNext()) {
                    return -1;
                }

                if (password.equals(savedPassword)) {
                    return id;
                }
            }
        }

        return -1;
    }

    public boolean updateProfileImage(long userId,
                                      String imageUri) {

        ContentValues values = new ContentValues();

        values.put("profile_image_uri", imageUri);

        int updated = db.update(
                "users",
                values,
                "id = ?",
                new String[]{String.valueOf(userId)}
        );

        return updated > 0;
    }

    public String getContactEmail(long itemId) {
        try (Cursor c = db.rawQuery("SELECT contact_email FROM online_items WHERE id = ?",
                new String[]{String.valueOf(itemId)})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    public long findUser(String identifier) {
        try (Cursor c = db.rawQuery("SELECT id FROM users WHERE email = ? COLLATE NOCASE OR username = ? COLLATE NOCASE LIMIT 2",
                new String[]{identifier, identifier})) {
            if (!c.moveToFirst()) return -1;
            long id = c.getLong(0);
            return c.moveToNext() ? -1 : id;
        }
    }

    public long saveOnlineUser(String username, String email) {
        long id = findUser(email);
        ContentValues values = new ContentValues();
        values.put("username", username);
        values.put("email", email);
        values.put("password", "");
        if (id != -1) {
            db.update("users", values, "id = ?", new String[]{String.valueOf(id)});
            return id;
        }
        return db.insert("users", null, values);
    }

    public String remoteId(long itemId) {
        try (Cursor c = db.rawQuery("SELECT remote_id FROM online_items WHERE id = ?", new String[]{String.valueOf(itemId)})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    public long localId(String remoteId) {
        try (Cursor c = db.rawQuery("SELECT id FROM online_items WHERE remote_id = ?", new String[]{remoteId})) {
            return c.moveToFirst() ? c.getLong(0) : -1;
        }
    }

    public long addItem(long userId, String name,
                        String description, String type,
                        String location, double latitude,
                        double longitude, String date,
                        String imageUri, String phone,
                        String category) {

        return addItem(userId, name, description, type,
                location, latitude, longitude, date,
                imageUri, phone, category, false);
    }

    public long addItem(long userId, String name,
                        String description, String type,
                        String location, double latitude,
                        double longitude, String date,
                        String imageUri, String phone,
                        String category, boolean showEmail) {

        ContentValues values = new ContentValues();

        values.put("user_id", userId);
        values.put("name", name);
        values.put("description", description);
        values.put("type", type);
        values.put("location", location);
        values.put("latitude", latitude);
        values.put("longitude", longitude);
        values.put("date", date);
        values.put("image_uri", imageUri);
        values.put("phone", phone);
        values.put("category", category);
        values.put("show_email", showEmail ? 1 : 0);
        values.put("created_at", System.currentTimeMillis());

        return db.insert("items", null, values);
    }

    public boolean deleteItem(long itemId, long userId) {

        int deleted = db.delete(
                "items",
                "id = ? AND user_id = ?",
                new String[]{
                        String.valueOf(itemId),
                        String.valueOf(userId)
                }
        );

        return deleted > 0;
    }

    public boolean moveToFound(long itemId, long userId) {

        ContentValues values = new ContentValues();

        values.put("status", "RETURNED");

        int updated = db.update(
                "items",
                values,
                "id = ? AND user_id = ? AND status = 'ACTIVE'",
                new String[]{
                        String.valueOf(itemId),
                        String.valueOf(userId)
                }
        );

        return updated > 0;
    }

    public Cursor getItemById(long itemId) {

        return db.rawQuery(
                "SELECT * FROM online_items WHERE id = ?",
                new String[]{String.valueOf(itemId)}
        );
    }

    public Cursor getUserById(long userId) {

        return db.rawQuery(
                "SELECT username, email, profile_image_uri " +
                        "FROM users WHERE id = ?",
                new String[]{String.valueOf(userId)}
        );
    }

    public Cursor getUserItems(long userId) {

        return db.rawQuery(
                "SELECT * FROM online_items WHERE user_id = ? " +
                        "ORDER BY created_at DESC, id DESC",
                new String[]{String.valueOf(userId)}
        );
    }

    public Cursor getLatestItems() {

        long now = System.currentTimeMillis();
        long yesterday = now - 24L * 60 * 60 * 1000;

        return db.rawQuery(
                "SELECT * FROM online_items WHERE status = 'ACTIVE' " +
                        "AND created_at >= ? AND created_at <= ? " +
                        "ORDER BY created_at DESC, id DESC",
                new String[]{
                        String.valueOf(yesterday),
                        String.valueOf(now)
                }
        );
    }

    public Cursor getFilteredItems(String type,
                                   String name,
                                   String category,
                                   String location,
                                   String date) {

        return db.rawQuery(
                "SELECT * FROM online_items WHERE type = ? " +
                        "AND status = 'ACTIVE' " +
                        "AND name LIKE ? " +
                        "AND location LIKE ? " +
                        "AND (? = '' OR category = ?) " +
                        "AND (? = '' OR date = ?) " +
                        "ORDER BY created_at DESC, id DESC",
                new String[]{
                        type,
                        "%" + name + "%",
                        "%" + location + "%",
                        category,
                        category,
                        date,
                        date
                }
        );
    }

    public Cursor getItems(String type) {

        return db.rawQuery(
                "SELECT * FROM online_items WHERE type = ? " +
                        "AND status = 'ACTIVE' " +
                        "ORDER BY created_at DESC, id DESC",
                new String[]{type}
        );
    }

    public Cursor getAllItems() {

        return db.rawQuery(
                "SELECT * FROM online_items WHERE status = 'ACTIVE' " +
                        "ORDER BY created_at DESC, id DESC",
                null
        );
    }

    public Cursor getReturnedItems() {

        return db.rawQuery(
                "SELECT * FROM online_items WHERE status = 'RETURNED' " +
                        "ORDER BY created_at DESC, id DESC",
                null
        );
    }

    public int getLostCount() {

        return countItems(
                "SELECT COUNT(*) FROM online_items " +
                        "WHERE type = 'LOST' AND status = 'ACTIVE'");
    }

    public int getFoundCount() {

        return countItems(
                "SELECT COUNT(*) FROM online_items " +
                        "WHERE type = 'FOUND' AND status = 'ACTIVE'");
    }

    public int getReturnedCount() {

        return countItems(
                "SELECT COUNT(*) FROM online_items WHERE status = 'RETURNED'");
    }

    public int getUsersCount() {

        return countItems("SELECT COUNT(*) FROM users");
    }

    private int countItems(String query) {

        try (Cursor c = db.rawQuery(query, null)) {

            if (c.moveToFirst()) {
                return c.getInt(0);
            }
        }

        return 0;
    }

    @Override
    public void close() {

        db.close();
    }
}