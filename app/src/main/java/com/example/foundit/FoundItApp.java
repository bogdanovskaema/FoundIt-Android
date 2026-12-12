package com.example.foundit;

import android.app.Activity;
import android.app.Application;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class FoundItApp extends Application implements Application.ActivityLifecycleCallbacks {
    private static FoundItApp app;
    private static Activity foreground;
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Runnable stop = () -> { if (foreground == null) { CloudItems.stop(); ChatUnread.stop(); } };

    @Override public void onCreate() { super.onCreate(); app = this; registerActivityLifecycleCallbacks(this); }

    static void connect() {
        if (app == null) return;
        FirebaseUser user = CloudItems.verified(app);
        String uid = user == null ? "" : user.getUid();
        android.content.SharedPreferences prefs = app.getSharedPreferences("online_cache",MODE_PRIVATE);
        if (!uid.equals(prefs.getString("uid",""))) {
            CloudItems.clear(app);
            ChatUnread.stop();
            prefs.edit().putString("uid",uid).apply();
        }
        CloudItems.start(app);
        ChatUnread.start(app);
        if (foreground instanceof HomeActivity) CloudItems.offerMigration((HomeActivity)foreground);
    }

    public static void logout(Activity activity) {
        CloudItems.clear(activity);
        ChatUnread.stop();
        FirebaseAuth.getInstance().signOut();
        activity.getSharedPreferences("session",MODE_PRIVATE).edit().clear().apply();
        activity.getSharedPreferences("online_cache",MODE_PRIVATE).edit().clear().apply();
        NotificationManager nm = activity.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancelAll();
        activity.startActivity(new Intent(activity,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        activity.finish();
    }

    static void changed() {
        if (foreground instanceof HomeActivity) ((HomeActivity)foreground).refreshOnline();
        else if (foreground instanceof ProfileActivity) ((ProfileActivity)foreground).refreshOnline();
    }

    static void unreadChanged() {
        if (foreground instanceof HomeActivity) ((HomeActivity)foreground).refreshUnread();
        else if (foreground instanceof ChatActivity) ((ChatActivity)foreground).refreshUnread();
    }

    static boolean viewing(String id) {
        return foreground instanceof ChatActivity && ((ChatActivity)foreground).isViewing(id);
    }

    static boolean visible() { return foreground != null; }
    static void toast(String s) { if (foreground != null && s != null) Toast.makeText(foreground,s,Toast.LENGTH_LONG).show(); }

    @Override public void onActivityResumed(Activity a) {
        foreground = a;
        handler.removeCallbacks(stop);
        connect();
        changed(); unreadChanged();
    }
    @Override public void onActivityPaused(Activity a) { if (foreground == a) { foreground = null; handler.postDelayed(stop,1500); } }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) { if (foreground == a) foreground = null; }
}
