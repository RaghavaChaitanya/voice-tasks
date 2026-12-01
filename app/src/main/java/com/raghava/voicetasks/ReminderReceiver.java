package com.raghava.voicetasks;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.List;

/** Shows the reminder notification and handles its "Done" and "Snooze" buttons. */
public class ReminderReceiver extends BroadcastReceiver {
    public static final String ACTION_FIRE = "com.raghava.voicetasks.FIRE";
    public static final String ACTION_DONE = "com.raghava.voicetasks.DONE";
    public static final String ACTION_SNOOZE = "com.raghava.voicetasks.SNOOZE";

    @Override
    public void onReceive(Context c, Intent intent) {
        long id = intent.getLongExtra(Reminders.EXTRA_ID, -1);
        if (id < 0) return;
        List<Task> tasks = TaskStore.load(c);
        Task t = TaskStore.find(tasks, id);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        int notifId = (int) (id ^ (id >>> 32));
        String action = intent.getAction();

        if (ACTION_DONE.equals(action)) {
            if (t != null) {
                t.status = Task.STATUS_DONE;
                t.doneAt = System.currentTimeMillis();
                TaskStore.save(c, tasks);
            }
            nm.cancel(notifId);
            return;
        }
        if (ACTION_SNOOZE.equals(action)) {
            nm.cancel(notifId);
            Reminders.scheduleAt(c, id, System.currentTimeMillis() + 60L * 60 * 1000);
            return;
        }

        // ACTION_FIRE
        if (t == null || t.isDone()) return;
        Reminders.createChannel(c);

        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(c, notifId, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, Reminders.CHANNEL_ID)
                : new Notification.Builder(c);
        String sub = (t.urgency == Task.URGENCY_HIGH ? "🔴 Urgent · " : "")
                + (t.category.isEmpty() ? "" : t.category + " · ") + "Tap to open";
        b.setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(t.text)
                .setContentText(sub)
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .setCategory(Notification.CATEGORY_REMINDER)
                .addAction(new Notification.Action.Builder(null, "Done",
                        actionPi(c, ACTION_DONE, id, notifId * 10 + 1)).build())
                .addAction(new Notification.Action.Builder(null, "Snooze 1 hr",
                        actionPi(c, ACTION_SNOOZE, id, notifId * 10 + 2)).build());
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH)
                .setDefaults(Notification.DEFAULT_ALL);
        try {
            nm.notify(notifId, b.build());
        } catch (SecurityException ignored) {
            // Notifications not allowed by the user.
        }
    }

    private static PendingIntent actionPi(Context c, String action, long id, int req) {
        Intent i = new Intent(c, ReminderReceiver.class);
        i.setAction(action);
        i.putExtra(Reminders.EXTRA_ID, id);
        return PendingIntent.getBroadcast(c, req, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
