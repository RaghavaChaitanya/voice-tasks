package com.raghava.voicetasks;

import android.content.Context;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Saves tasks on the phone as JSON in SharedPreferences. */
public final class TaskStore {
    private static final String PREFS = "voice_tasks";
    private static final String KEY_TASKS = "tasks";
    private static final String KEY_LANG = "speech_lang";

    private TaskStore() { }

    public static synchronized List<Task> load(Context c) {
        List<Task> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_TASKS, "[]"));
            for (int i = 0; i < arr.length(); i++) list.add(Task.fromJson(arr.getJSONObject(i)));
        } catch (Exception ignored) { }
        return list;
    }

    public static synchronized void save(Context c, List<Task> tasks) {
        JSONArray arr = new JSONArray();
        try {
            for (Task t : tasks) arr.put(t.toJson());
        } catch (Exception ignored) { }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_TASKS, arr.toString()).apply();
    }

    public static Task find(List<Task> tasks, long id) {
        for (Task t : tasks) if (t.id == id) return t;
        return null;
    }

    /** "en-IN" or "kn-IN". */
    public static String getLang(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LANG, "en-IN");
    }

    public static void setLang(Context c, String lang) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LANG, lang).apply();
    }

    /** "offline" (on-device models) or "google". */
    public static String getEngine(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("speech_engine", "offline");
    }

    public static void setEngine(Context c, String engine) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("speech_engine", engine).apply();
    }
}
