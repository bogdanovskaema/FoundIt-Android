package com.example.foundit;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import java.util.*;

public final class ChatUnread {
    private static final String CHANNEL = "foundit_messages";
    private static final Map<String, State> states = new HashMap<>();
    private static ListenerRegistration chats;
    private static String uid;
    private static Context app;
    private static Timestamp startedAt;

    private static class State {
        String name;
        ListenerRegistration messages, read;
        List<DocumentSnapshot> docs = new ArrayList<>();
        Timestamp lastRead, requested;
        boolean readLoaded, baseline;
        Set<String> seen = new HashSet<>();
        int unread;
        void stop() { if (messages != null) messages.remove(); if (read != null) read.remove(); }
    }

    static void start(Context context) {
        FirebaseUser user = CloudItems.verified(context);
        if (user == null) { stop(); return; }
        if (chats != null && user.getUid().equals(uid)) return;
        stop(); app = context.getApplicationContext(); uid = user.getUid(); startedAt = Timestamp.now();
        final String owner = uid;
        chats = FirebaseFirestore.getInstance().collection("chats").whereArrayContains("members",owner)
            .addSnapshotListener(MetadataChanges.INCLUDE,(snapshot,error) -> {
                if (!owner.equals(uid) || snapshot == null || error != null || snapshot.getMetadata().isFromCache()) return;
                Set<String> active = new HashSet<>();
                for (DocumentSnapshot d : snapshot.getDocuments()) {
                    String id = d.getId(); active.add(id);
                    if (!states.containsKey(id)) attach(d, owner);
                }
                for (String id : new ArrayList<>(states.keySet())) if (!active.contains(id)) states.remove(id).stop();
                FoundItApp.unreadChanged();
            });
    }

    private static void attach(DocumentSnapshot chat, String owner) {
        String id = chat.getId();
        State state = new State(); state.name = "New message";
        Object names = chat.get("names");
        if (names instanceof Map) for (Map.Entry<?,?> entry : ((Map<?,?>)names).entrySet())
            if (!owner.equals(entry.getKey())) state.name = String.valueOf(entry.getValue());
        states.put(id,state);
        state.read = chat.getReference().collection("reads").document(owner)
            .addSnapshotListener(MetadataChanges.INCLUDE,(snapshot,error) -> {
                if (states.get(id) != state || snapshot == null || error != null || snapshot.getMetadata().isFromCache()) return;
                state.lastRead = snapshot.getTimestamp("lastRead");
                state.readLoaded = true;
                notifyNew(id,state,owner);
                recount(id,state);
                if (FoundItApp.viewing(id)) markRead(id);
            });
        state.messages = chat.getReference().collection("messages").orderBy("sentAt",Query.Direction.ASCENDING)
            .addSnapshotListener(MetadataChanges.INCLUDE,(snapshot,error) -> {
                if (states.get(id) != state || snapshot == null || error != null || snapshot.getMetadata().isFromCache()) return;
                state.docs = snapshot.getDocuments();
                notifyNew(id,state,owner);
                recount(id,state);
                if (FoundItApp.viewing(id)) markRead(id);
            });
    }

    private static void notifyNew(String id, State state, String owner) {
        if (!state.readLoaded) return;
        for (DocumentSnapshot d : state.docs) {
            Timestamp time = d.getTimestamp("sentAt");
            if (time == null || d.getMetadata().hasPendingWrites()) continue;
            if (state.seen.add(d.getId()) && !owner.equals(d.getString("senderId"))
                    && after(time, state.lastRead) && after(time, startedAt) && !FoundItApp.viewing(id)) {
                notifyMessage(id,state.name);
            }
        }
    }

    private static boolean after(Timestamp a,Timestamp b) { return a != null && (b == null || a.compareTo(b)>0); }

    private static void recount(String id,State s) {
        if (!s.readLoaded) return;
        int count=0;
        Timestamp cutoff = after(s.requested,s.lastRead) ? s.requested : s.lastRead;
        for (DocumentSnapshot d : s.docs) if (!uid.equals(d.getString("senderId")) && after(d.getTimestamp("sentAt"),cutoff)) count++;
        if (count != s.unread) { s.unread=count; FoundItApp.unreadChanged(); }
    }

    static void markRead(String id) {
        State s=states.get(id);
        if (s==null || !s.readLoaded || !FoundItApp.viewing(id)) return;
        Timestamp newest=null;
        for (DocumentSnapshot d : s.docs) if (!uid.equals(d.getString("senderId")) && after(d.getTimestamp("sentAt"),newest)) newest=d.getTimestamp("sentAt");
        if (!after(newest,s.lastRead) || !after(newest,s.requested)) return;
        final Timestamp seen=newest;
        s.requested=seen; recount(id,s);
        DocumentReference ref=FirebaseFirestore.getInstance().collection("chats").document(id).collection("reads").document(uid);
        FirebaseFirestore.getInstance().runTransaction(t -> {
            Timestamp current=t.get(ref).getTimestamp("lastRead");
            if (after(seen,current)) t.set(ref,Collections.singletonMap("lastRead",seen));
            return null;
        }).addOnFailureListener(e -> { if(states.get(id)==s && seen.equals(s.requested)) { s.requested=null; recount(id,s); } });
        NotificationManager manager=app.getSystemService(NotificationManager.class);
        if(manager!=null) manager.cancel(id.hashCode());
    }

    static int count(String chatId) { State s=states.get(chatId); return s==null?0:s.unread; }
    static int total() { int total=0; for(State s:states.values()) total+=s.unread; return total; }

    static void stop() {
        if(chats!=null) chats.remove(); chats=null;
        for(State s:states.values()) s.stop(); states.clear(); uid=null;
    }

    private static void notifyMessage(String id,String name) {
        if (app == null || !FoundItApp.visible()) return;
        if (Build.VERSION.SDK_INT>=33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) return;
        NotificationManager manager=app.getSystemService(NotificationManager.class);
        if(manager==null) return;
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Found It messages",NotificationManager.IMPORTANCE_DEFAULT));
        Intent intent=new Intent(app,ChatActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending=PendingIntent.getActivity(app,id.hashCode(),intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder=new NotificationCompat.Builder(app,CHANNEL)
            .setSmallIcon(R.drawable.foundit_pin).setContentTitle("New Found It message")
            .setContentText("You have a new message from " + name).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true).setContentIntent(pending).setPriority(NotificationCompat.PRIORITY_DEFAULT);
        manager.notify(id.hashCode(),builder.build());
    }
}
