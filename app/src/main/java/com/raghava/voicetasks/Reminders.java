package com.raghava.voicetasks;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.List;

/** Schedules and cancels reminder alarms for tasks. */
public final class Reminders {
    public static final String CHANNEL_ID = "task_reminders";
    public static final String EXTRA_ID = "task_id";
    /** Reminder time used when a task has a date but no time. */
    public static final int DEFAULT_HOUR = 9;

    private Reminders() { }

    public static void createChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Task reminders",
                    NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Reminders for tasks with a due time");
            c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    /** When the reminder for this task should fire, or 0 if none. */
    public static long fireTime(Task t) {
        if (!t.remind || t.due == 0 || t.isDone()) return 0;
        if (t.hasTime) return t.due;
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(t.due);
        c.set(java.util.Calendar.HOUR_OF_DAY, DEFAULT_HOUR);
        c.set(java.util.Calendar.MINUTE, 0);
        return c.getTimeInMillis();
    }

    public static void schedule(Context c, Task t) {
        cancel(c, t);
        long when = fireTime(t);
        if (when <= System.currentTimeMillis()) return;
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = pending(c, t.id);
        boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
    }

    public static void scheduleAt(Context c, long id, long when) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = pending(c, id);
        boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
    }

    public static void cancel(Context c, Task t) {
        c.getSystemService(AlarmManager.class).cancel(pending(c, t.id));
    }

    public static void rescheduleAll(Context c) {
        List<Task> tasks = TaskStore.load(c);
        for (Task t : tasks) schedule(c, t);
    }

    public static boolean canExact(Context c) {
        return Build.VERSION.SDK_INT < 31
                || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    private static PendingIntent pending(Context c, long id) {
        Intent i = new Intent(c, ReminderReceiver.class);
        i.setAction(ReminderReceiver.ACTION_FIRE);
        i.putExtra(EXTRA_ID, id);
        return PendingIntent.getBroadcast(c, (int) (id ^ (id >>> 32)), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
