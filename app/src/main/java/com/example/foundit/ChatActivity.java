package com.example.foundit;

import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.graphics.Insets;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;

import java.util.*;
import java.text.SimpleDateFormat;

public class ChatActivity extends AppCompatActivity {

    private final int pink = Color.parseColor("#D63384");
    private final int background = Color.parseColor("#FCE4EC");
    private final int white = Color.parseColor("#FFF9FC");
    private final int dark = Color.parseColor("#94536F");

    private FirebaseAuth auth;
    private FirebaseFirestore firestore;

    private LinearLayout root;
    private LinearLayout listContainer;

    private ListenerRegistration chatListener;
    private ListenerRegistration messageListener;

    private final ArrayList<DocumentSnapshot> conversations =
            new ArrayList<>();

    private String accountEmail;
    private String accountUsername;
    private String onlineUsername;
    private String uid;
    private String currentChatId;
    private String searchText = "";
    private String shareItem, shareText;
    private boolean showingList;

    public boolean isViewing(String id) { return id != null && id.equals(currentChatId); }
    public void refreshUnread() {
        if (showingList && listContainer != null) renderConversations();
        if (currentChatId != null) ChatUnread.markRead(currentChatId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        shareItem = getIntent().getStringExtra("share_item");
        shareText = getIntent().getStringExtra("share_text");
        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();

        long userId = getSharedPreferences("session", MODE_PRIVATE)
                .getLong("user_id", -1);

        if (userId == -1) {
            finish();
            return;
        }

        try (DatabaseHelper db = new DatabaseHelper(this);
             Cursor c = db.getUserById(userId)) {

            if (c.moveToFirst()) {
                accountEmail = c.getString(
                        c.getColumnIndexOrThrow("email"));

                accountUsername = c.getString(
                        c.getColumnIndexOrThrow("username"));
            }
        }

        if (accountEmail == null || accountUsername == null) {
            toast("Account not found!");
            finish();
            return;
        }

        createScreen();
        header("Connecting...", false, this::finish);
        FirebaseUser user = auth.getCurrentUser();

        if (user != null &&
                accountEmail.equalsIgnoreCase(user.getEmail())) {
            checkVerification();
        } else {
            auth.signOut();
            showLogin();
        }
    }

    private void createScreen() {

        stopListeners();
        showingList = false;

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(background);

        setContentView(root);

        ViewCompat.setOnApplyWindowInsetsListener(
                root, (view, insets) -> {

                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                                    | WindowInsetsCompat.Type.ime());

                    view.setPadding(bars.left, bars.top,
                            bars.right, bars.bottom);

                    return insets;
                });
    }

    private void header(String title, boolean showAdd,
                        Runnable backAction) {

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(pink);
        bar.setPadding(dp(12), dp(8), dp(12), dp(8));

        TextView back = text("←", 27, Color.WHITE, true);
        back.setPadding(dp(10), dp(8), dp(10), dp(8));
        back.setContentDescription("Back");
        back.setOnClickListener(v -> backAction.run());

        bar.addView(back);

        TextView heading = text(title, 23, Color.WHITE, true);

        bar.addView(heading, new LinearLayout.LayoutParams(
                0, -2, 1));

        if (showAdd) {
            TextView add = text("+", 32, Color.WHITE, true);
            add.setPadding(dp(16), dp(5), dp(16), dp(5));
            add.setContentDescription("New conversation");
            add.setOnClickListener(v -> searchUser());

            bar.addView(add);
        }

        root.addView(bar);
    }

    private LinearLayout content() {

        LinearLayout layout = new LinearLayout(this);

        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(24), dp(24), dp(24), dp(24));

        root.addView(layout);

        return layout;
    }

    private void showLogin() {

        createScreen();

        header("Connect Chat", false, this::finish);

        LinearLayout layout = content();

        layout.addView(text(
                "Activate your online chat account",
                22, pink, true));

        layout.addView(text(accountUsername, 20, pink, true));
        layout.addView(text(accountEmail, 16, dark, false));

        EditText password = new EditText(this);

        password.setHint("Password");
        password.setInputType(
                InputType.TYPE_CLASS_TEXT |
                        InputType.TYPE_TEXT_VARIATION_PASSWORD);

        layout.addView(password);

        Button login = button("Sign in");
        Button register = button("Create online account");

        layout.addView(login);
        layout.addView(register);

        login.setOnClickListener(v -> {

            String pass = password.getText().toString();

            if (pass.isEmpty()) {
                toast("Enter your password!");
                return;
            }

            auth.signInWithEmailAndPassword(accountEmail, pass)
                    .addOnSuccessListener(this,
                            result -> checkVerification())
                    .addOnFailureListener(this,
                            e -> toast(e.getMessage()));
        });

        register.setOnClickListener(v -> {

            String pass = password.getText().toString();

            if (pass.length() < 8
                    || !pass.matches(".*[a-zA-Z].*")
                    || !pass.matches(".*[0-9].*")) {

                password.setError(
                        "Minimum 8 characters, one letter and one number");

                return;
            }

            auth.createUserWithEmailAndPassword(accountEmail, pass)
                    .addOnSuccessListener(this, result -> {

                        FirebaseUser user = auth.getCurrentUser();

                        if (user != null) {
                            user.sendEmailVerification()
                                    .addOnSuccessListener(this,
                                            unused -> toast(
                                                    "Verification email sent!"))
                                    .addOnFailureListener(this,
                                            e -> toast(e.getMessage()));
                        }

                        showVerification();
                    })
                    .addOnFailureListener(this,
                            e -> toast(e.getMessage()));
        });
    }

    private void showVerification() {

        createScreen();

        header("Verify email", false, this::finish);

        LinearLayout layout = content();

        layout.addView(text(
                "Please verify your email address.",
                22, pink, true));

        layout.addView(text(accountEmail, 17, dark, false));

        Button resend = button("Resend verification email");
        Button checked = button("I verified my email");
        Button back = button("Sign out of Chat");

        layout.addView(resend);
        layout.addView(checked);
        layout.addView(back);

        resend.setOnClickListener(v -> {

            FirebaseUser user = auth.getCurrentUser();

            if (user != null) {
                user.sendEmailVerification()
                        .addOnSuccessListener(this,
                                unused -> toast("Email sent!"))
                        .addOnFailureListener(this,
                                e -> toast(e.getMessage()));
            }
        });

        checked.setOnClickListener(v -> checkVerification());

        back.setOnClickListener(v -> {
            auth.signOut();
            showLogin();
        });
    }

    private void checkVerification() {

        FirebaseUser user = auth.getCurrentUser();

        if (user == null ||
                !accountEmail.equalsIgnoreCase(user.getEmail())) {

            auth.signOut();
            showLogin();
            return;
        }

        user.reload()
                .addOnSuccessListener(this, unused -> {

                    FirebaseUser updated = auth.getCurrentUser();

                    if (updated != null && updated.isEmailVerified()) {

                        uid = updated.getUid();

                        updated.getIdToken(true)
                                .addOnSuccessListener(this,
                                        token -> publishProfile())
                                .addOnFailureListener(this,
                                        e -> toast(e.getMessage()));
                    } else {
                        showVerification();
                    }
                })
                .addOnFailureListener(this, e -> {
                    toast(e.getMessage());
                    showLogin();
                });
    }

    private void publishProfile() {

        String usernameKey =
                accountUsername.toLowerCase(Locale.ROOT);

        String emailKey =
                accountEmail.toLowerCase(Locale.ROOT);

        if (usernameKey.contains("/")
                || emailKey.contains("/")
                || usernameKey.length() > 80) {

            toast("This account name is not supported in Chat.");
            finish();
            return;
        }

        DocumentReference profile =
                firestore.collection("profiles").document(uid);

        DocumentReference usernameRef =
                firestore.collection("usernames")
                        .document("u_" + usernameKey);

        DocumentReference emailRef =
                firestore.collection("emails")
                        .document("e_" + emailKey);

        firestore.runTransaction(transaction -> {

            DocumentSnapshot existing = transaction.get(profile);

            if (existing.exists()) {
                return existing.getString("username");
            }

            DocumentSnapshot existingName =
                    transaction.get(usernameRef);

            DocumentSnapshot existingEmail =
                    transaction.get(emailRef);

            if (existingName.exists()
                    && !uid.equals(existingName.getString("uid"))) {

                throw new FirebaseFirestoreException(
                        "Username already taken online.",
                        FirebaseFirestoreException.Code.ALREADY_EXISTS);
            }

            if (existingEmail.exists()
                    && !uid.equals(existingEmail.getString("uid"))) {

                throw new FirebaseFirestoreException(
                        "Email already connected.",
                        FirebaseFirestoreException.Code.ALREADY_EXISTS);
            }

            Map<String, Object> profileData = new HashMap<>();

            profileData.put("username", accountUsername);
            profileData.put("usernameKey", usernameKey);

            Map<String, Object> lookup = new HashMap<>();

            lookup.put("uid", uid);

            transaction.set(profile, profileData);

            if (!existingName.exists()) {
                transaction.set(usernameRef, lookup);
            }

            if (!existingEmail.exists()) {
                transaction.set(emailRef, lookup);
            }

            return accountUsername;

        }).addOnSuccessListener(this, username -> {

            onlineUsername = username;
            try (DatabaseHelper db = new DatabaseHelper(this)) {
                db.saveOnlineUser(onlineUsername, accountEmail);
            }
            FoundItApp.connect();
            showConversations();

        }).addOnFailureListener(this, e -> {
            if (e instanceof FirebaseFirestoreException && ((FirebaseFirestoreException)e).getCode() == FirebaseFirestoreException.Code.ALREADY_EXISTS) {
                EditText input = new EditText(this);
                input.setHint("New username");
                AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Username already taken online")
                    .setView(input).setNegativeButton("Cancel", (d,w) -> finish()).setPositiveButton("Save", null).create();
                dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    String name = input.getText().toString().trim();
                    if (!OnlineAccount.validName(name)) { input.setError("Invalid username"); return; }
                    accountUsername = name;
                    try (DatabaseHelper db = new DatabaseHelper(this)) { db.saveOnlineUser(name,accountEmail); }
                    dialog.dismiss(); publishProfile();
                }));
                dialog.show();
            } else toast(e.getMessage());
        });
    }

    private void showConversations() {

        createScreen();

        currentChatId = null;
        showingList = true;
        searchText = "";

        header("Messages", true, this::finish);
        if (shareItem != null) {
            TextView notice = text("Choose a conversation to share this item", 15, pink, true);
            notice.setPadding(dp(16),dp(8),dp(16),dp(4));
            root.addView(notice);
        }

        EditText search = new EditText(this);

        search.setHint("Search conversations");
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setPadding(dp(18), dp(12), dp(18), dp(12));
        search.setBackground(rounded(white, 26));

        LinearLayout.LayoutParams searchParams =
                new LinearLayout.LayoutParams(-1, dp(50));

        searchParams.setMargins(
                dp(16), dp(14), dp(16), dp(10));

        root.addView(search, searchParams);

        ScrollView scroll = new ScrollView(this);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(dp(14), 0, dp(14), dp(14));

        scroll.addView(listContainer);

        root.addView(scroll,
                new LinearLayout.LayoutParams(-1, 0, 1));

        search.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s, int start,
                    int count, int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s, int start,
                    int before, int count) {

                searchText = s.toString()
                        .toLowerCase(Locale.ROOT);

                renderConversations();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        conversations.clear();

        chatListener = firestore.collection("chats")
                .whereArrayContains("members", uid)
                .addSnapshotListener((snapshot, error) -> {

                    if (error != null) {
                        toast(error.getMessage());
                        return;
                    }

                    if (snapshot == null) {
                        return;
                    }

                    conversations.clear();
                    conversations.addAll(snapshot.getDocuments());

                    conversations.sort((a, b) -> {

                        Timestamp first = a.getTimestamp("lastAt");
                        Timestamp second = b.getTimestamp("lastAt");

                        long firstTime = first == null ? 0 :
                                first.toDate().getTime();

                        long secondTime = second == null ? 0 :
                                second.toDate().getTime();

                        return Long.compare(secondTime, firstTime);
                    });

                    renderConversations();
                });
    }

    private void renderConversations() {

        listContainer.removeAllViews();

        for (DocumentSnapshot document : conversations) {

            List<?> members = (List<?>) document.get("members");
            Map<?, ?> names = (Map<?, ?>) document.get("names");

            if (members == null || names == null) {
                continue;
            }

            String otherUid = null;

            for (Object member : members) {
                if (!uid.equals(member)) {
                    otherUid = member.toString();
                    break;
                }
            }

            if (otherUid == null) {
                continue;
            }

            Object nameValue = names.get(otherUid);

            String name = nameValue == null ?
                    "User" : nameValue.toString();

            if (name.isEmpty()) {
                continue;
            }

            if (!name.toLowerCase(Locale.ROOT)
                    .contains(searchText)) {
                continue;
            }

            LinearLayout row = new LinearLayout(this);

            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(16), dp(12), dp(16));
            row.setBackground(rounded(white, 20));

            TextView avatar = text(
                    name.substring(0, 1)
                            .toUpperCase(Locale.ROOT),
                    22, pink, true);

            avatar.setGravity(Gravity.CENTER);

            avatar.setBackground(rounded(
                    Color.parseColor("#F8BBD0"), 30));

            row.addView(avatar,
                    new LinearLayout.LayoutParams(dp(48), dp(48)));

            LinearLayout details = new LinearLayout(this);

            details.setOrientation(LinearLayout.VERTICAL);
            details.setPadding(dp(12), 0, dp(8), 0);

            details.addView(text(name, 19, pink, true));

            String last = document.getString("lastMessage");

            TextView preview = text(
                    last == null || last.isEmpty() ?
                            "Start a conversation" : last,
                    14, dark, false);

            preview.setSingleLine(true);

            details.addView(preview);

            row.addView(details,
                    new LinearLayout.LayoutParams(0, -2, 1));

            LinearLayout meta = new LinearLayout(this);
            meta.setOrientation(LinearLayout.VERTICAL);
            meta.setGravity(Gravity.END);
            meta.addView(text(formatTime(document.getTimestamp("lastAt")), 11, dark, false));
            int unread = ChatUnread.count(document.getId());
            if (unread > 0) {
                TextView badge = text(String.valueOf(unread), 12, Color.WHITE, true);
                badge.setPadding(dp(8),dp(3),dp(8),dp(3));
                badge.setGravity(Gravity.CENTER);
                badge.setBackground(rounded(pink, 20));
                meta.addView(badge);
            }
            row.addView(meta);

            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(-1, -2);

            params.bottomMargin = dp(9);

            listContainer.addView(row, params);

            row.setOnClickListener(v ->
                    openConversation(document.getId(), name));
        }

        if (listContainer.getChildCount() == 0) {

            String message = searchText.isEmpty()
                    ? "No conversations yet. Tap + to start a new one."
                    : "No matching conversations.";

            listContainer.addView(text(
                    message, 16, dark, false));
        }
    }

    private void searchUser() {

        EditText input = new EditText(this);

        input.setHint("Username or email");
        input.setSingleLine(true);

        new AlertDialog.Builder(this)
                .setTitle("New conversation")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Search", (dialog, which) -> {

                    String query = input.getText().toString()
                            .trim().toLowerCase(Locale.ROOT);

                    if (query.isEmpty() || query.contains("/")) {
                        toast("Enter a valid username or email.");
                        return;
                    }

                    String collection = query.contains("@")
                            ? "emails" : "usernames";

                    String key = query.contains("@")
                            ? "e_" + query : "u_" + query;

                    firestore.collection(collection)
                            .document(key)
                            .get(Source.SERVER)
                            .addOnSuccessListener(this, result -> {

                                String otherUid =
                                        result.getString("uid");

                                if (otherUid == null) {
                                    toast("User not found!");
                                    return;
                                }

                                if (uid.equals(otherUid)) {
                                    toast("You cannot message yourself.");
                                    return;
                                }

                                firestore.collection("profiles")
                                        .document(otherUid)
                                        .get(Source.SERVER)
                                        .addOnSuccessListener(this, profile -> {

                                            String name =
                                                    profile.getString("username");

                                            if (name == null) {
                                                toast("User not found!");
                                                return;
                                            }

                                            new AlertDialog.Builder(this)
                                                    .setTitle(name)
                                                    .setMessage(
                                                            "Start a conversation?")
                                                    .setNegativeButton(
                                                            "Cancel", null)
                                                    .setPositiveButton(
                                                            "Message",
                                                            (d, w) -> createChat(
                                                                    otherUid, name))
                                                    .show();
                                        })
                                        .addOnFailureListener(this,
                                                e -> toast(e.getMessage()));
                            })
                            .addOnFailureListener(this,
                                    e -> toast(e.getMessage()));
                })
                .show();
    }

    private void createChat(String otherUid, String otherName) {

        List<String> members =
                new ArrayList<>(Arrays.asList(uid, otherUid));

        Collections.sort(members);

        String chatId = members.get(0) + "_" + members.get(1);

        DocumentReference chatRef =
                firestore.collection("chats").document(chatId);

        firestore.runTransaction(transaction -> {

                    DocumentSnapshot snapshot = transaction.get(chatRef);

                    if (!snapshot.exists()) {

                        Map<String, Object> names = new HashMap<>();

                        names.put(uid, onlineUsername);
                        names.put(otherUid, otherName);

                        Map<String, Object> chat = new HashMap<>();

                        chat.put("members", members);
                        chat.put("names", names);
                        chat.put("lastMessage", "");
                        chat.put("lastAt", FieldValue.serverTimestamp());

                        transaction.set(chatRef, chat);
                    }

                    return null;

                }).addOnSuccessListener(this, unused ->
                        openConversation(chatId, otherName))

                .addOnFailureListener(this,
                        e -> toast(e.getMessage()));
    }

    private void openConversation(String chatId, String otherName) {

        createScreen();

        currentChatId = chatId;
        ChatUnread.markRead(chatId);

        header(otherName, false, this::showConversations);

        ScrollView messageScroll = new ScrollView(this);

        LinearLayout messages = new LinearLayout(this);

        messages.setOrientation(LinearLayout.VERTICAL);
        messages.setPadding(dp(14), dp(16), dp(14), dp(12));

        messageScroll.addView(messages);

        root.addView(messageScroll,
                new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout inputRow = new LinearLayout(this);

        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(dp(10), dp(8), dp(10), dp(10));

        EditText input = new EditText(this);

        input.setHint("Type a message...");
        if (shareItem != null && shareText != null) input.setText(shareText);
        input.setTextSize(16);
        input.setMaxLines(4);
        input.setPadding(dp(16), dp(10), dp(16), dp(10));
        input.setBackground(rounded(white, 24));

        inputRow.addView(input,
                new LinearLayout.LayoutParams(0, -2, 1));

        Button send = button("➤");

        send.setContentDescription("Send message");

        LinearLayout.LayoutParams sendParams =
                new LinearLayout.LayoutParams(dp(55), dp(52));

        sendParams.setMargins(dp(7), 0, 0, 0);

        inputRow.addView(send, sendParams);

        root.addView(inputRow);

        DocumentReference chatRef =
                firestore.collection("chats").document(chatId);

        messageListener = chatRef.collection("messages")
                .orderBy("sentAt", Query.Direction.ASCENDING)
                .addSnapshotListener((snapshot, error) -> {

                    if (error != null) {
                        toast(error.getMessage());
                        return;
                    }

                    if (snapshot == null) {
                        return;
                    }

                    messages.removeAllViews();

                    for (DocumentSnapshot message :
                            snapshot.getDocuments()) {

                        String sender = message.getString("senderId");
                        String body = message.getString("text");

                        boolean mine = uid.equals(sender);

                        LinearLayout bubble = new LinearLayout(this);

                        bubble.setOrientation(LinearLayout.VERTICAL);
                        bubble.setPadding(
                                dp(13), dp(8), dp(13), dp(8));

                        bubble.setBackground(rounded(
                                mine ?
                                        Color.parseColor("#F8BBD0")
                                        : white, 18));

                        TextView bodyView = text(
                                body == null ? "" : body,
                                16, Color.parseColor("#51283C"), false);

                        bodyView.setMaxWidth((int)
                                (getResources().getDisplayMetrics()
                                        .widthPixels * 0.68));

                        bubble.addView(bodyView);
                        String shared = message.getString("sharedItemId");
                        if (shared != null && !shared.isEmpty()) {
                            try (DatabaseHelper db = new DatabaseHelper(this)) {
                                long localId = db.localId(shared);
                                if (localId != -1) try (Cursor item = db.getItemById(localId)) {
                                    if (item.moveToFirst()) {
                                        String uri = item.getString(item.getColumnIndexOrThrow("image_uri"));
                                        if (uri != null && !uri.isEmpty()) {
                                            ImageView preview = new ImageView(this);
                                            preview.setLayoutParams(new LinearLayout.LayoutParams(dp(180),dp(120)));
                                            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                                            try { preview.setImageURI(android.net.Uri.parse(uri)); } catch (SecurityException ignored) {}
                                            if (preview.getDrawable() != null) bubble.addView(preview);
                                        }
                                    }
                                }
                            }
                            TextView link = text("View shared item →", 15, pink, true);
                            link.setPadding(0,dp(8),0,dp(3));
                            link.setOnClickListener(v -> CloudItems.openShared(this, shared));
                            bubble.addView(link);
                        }

                        TextView time = text(
                                formatTime(message.getTimestamp("sentAt")),
                                11, dark, false);

                        time.setGravity(Gravity.END);

                        bubble.addView(time);

                        LinearLayout.LayoutParams bubbleParams =
                                new LinearLayout.LayoutParams(-2, -2);

                        bubbleParams.gravity =
                                mine ? Gravity.END : Gravity.START;

                        bubbleParams.bottomMargin = dp(10);

                        messages.addView(bubble, bubbleParams);
                    }

                    ChatUnread.markRead(chatId);
                    messageScroll.post(() ->
                            messageScroll.fullScroll(View.FOCUS_DOWN));
                });

        send.setOnClickListener(v -> {

            String body = input.getText().toString().trim();

            if (body.isEmpty()) {
                return;
            }

            if (body.length() > 2000) {
                toast("Message is too long!");
                return;
            }

            Map<String, Object> message = new HashMap<>();

            message.put("senderId", uid);
            message.put("text", body);
            message.put("sentAt", FieldValue.serverTimestamp());
            final String attachment = shareItem;
            if (attachment != null) message.put("sharedItemId", attachment);

            Map<String, Object> update = new HashMap<>();

            update.put("lastMessage", body);
            update.put("lastAt", FieldValue.serverTimestamp());

            WriteBatch batch = firestore.batch();

            batch.set(chatRef.collection("messages").document(),
                    message);

            batch.update(chatRef, update);

            send.setEnabled(false);

            batch.commit()
                    .addOnSuccessListener(this, unused -> {

                        if (input.getText().toString().trim()
                                .equals(body)) {
                            input.setText("");
                        }

                        if (attachment != null && attachment.equals(shareItem)) {
                            shareItem = null;
                            shareText = null;
                            getIntent().removeExtra("share_item");
                            getIntent().removeExtra("share_text");
                        }
                        send.setEnabled(true);
                    })
                    .addOnFailureListener(this, e -> {
                        send.setEnabled(true);
                        toast(e.getMessage());
                    });
        });
    }

    private TextView text(String value, int size,
                          int color, boolean bold) {

        TextView view = new TextView(this);

        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);

        view.setTypeface(Typeface.SERIF,
                bold ? Typeface.BOLD : Typeface.NORMAL);

        return view;
    }

    private Button button(String value) {

        Button button = new Button(this);

        button.setText(value);
        button.setTextColor(Color.WHITE);
        button.setTextSize(15);
        button.setAllCaps(false);

        button.setBackgroundTintList(
                ColorStateList.valueOf(pink));

        return button;
    }

    private GradientDrawable rounded(int color, int radius) {

        GradientDrawable drawable = new GradientDrawable();

        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));

        return drawable;
    }

    private String formatTime(Timestamp timestamp) {

        if (timestamp == null) {
            return "";
        }

        return new SimpleDateFormat(
                "dd/MM HH:mm", Locale.getDefault())
                .format(timestamp.toDate());
    }

    private void toast(String message) {

        Toast.makeText(this,
                message == null ? "Something went wrong" : message,
                Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {

        return (int) (value *
                getResources().getDisplayMetrics().density);
    }

    private void stopListeners() {

        if (chatListener != null) {
            chatListener.remove();
            chatListener = null;
        }

        if (messageListener != null) {
            messageListener.remove();
            messageListener = null;
        }
    }

    @Override
    public void onBackPressed() {

        if (currentChatId != null) {
            showConversations();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {

        stopListeners();
        super.onDestroy();
    }
}
