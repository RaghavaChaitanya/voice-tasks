package com.raghava.voicetasks;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Voice Tasks: tap the mic, speak, and the phrase is added as a pending task.
 * Tap a task to mark it done; long-press to edit or delete it.
 * Tasks are saved on the phone (SharedPreferences), so they survive restarts.
 */
public class MainActivity extends Activity {

    private static final int REQ_SPEECH = 42;
    private static final String PREFS = "voice_tasks";
    private static final String KEY_TASKS = "tasks";

    private static class Task {
        String text;
        boolean done;
        long created;
        Task(String text, boolean done, long created) {
            this.text = text; this.done = done; this.created = created;
        }
    }

    private final List<Task> tasks = new ArrayList<>();
    private LinearLayout listBox;
    private TextView countView;
    private EditText input;
    private boolean night;

    // Colours
    private int accent, bg, card, ink, muted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        accent = night ? Color.parseColor("#FF7A4D") : Color.parseColor("#E0572B");
        bg = night ? Color.parseColor("#121212") : Color.parseColor("#FAF7F5");
        card = night ? Color.parseColor("#1F1F1F") : Color.WHITE;
        ink = night ? Color.parseColor("#F2F2F2") : Color.parseColor("#1C1C1C");
        muted = night ? Color.parseColor("#9A9A9A") : Color.parseColor("#7A7A7A");

        loadTasks();
        setContentView(buildUi());
        render();
    }

    // ---------- UI ----------

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(night ? Color.parseColor("#1A1A1A") : accent);
        header.setPadding(dp(20), dp(24), dp(20), dp(18));
        TextView title = new TextView(this);
        title.setText("Voice Tasks");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        countView = new TextView(this);
        countView.setTextSize(15);
        countView.setTextColor(Color.parseColor("#FFE3D8"));
        header.addView(title);
        header.addView(countView);
        root.addView(header);

        // Task list
        ScrollView scroll = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(12), dp(12), dp(12), dp(12));
        scroll.addView(listBox);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom bar: type field + add, then big mic button
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(16), dp(10), dp(16), dp(20));
        bottom.setBackgroundColor(card);

        LinearLayout typeRow = new LinearLayout(this);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        typeRow.setGravity(Gravity.CENTER_VERTICAL);
        input = new EditText(this);
        input.setHint("Or type a task…");
        input.setTextColor(ink);
        input.setHintTextColor(muted);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                addTyped();
                return true;
            }
            return false;
        });
        Button add = new Button(this);
        add.setText("Add");
        add.setOnClickListener(v -> addTyped());
        typeRow.addView(input, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        typeRow.addView(add);
        bottom.addView(typeRow);

        Button mic = new Button(this);
        mic.setText("🎤   Tap and speak a task");
        mic.setAllCaps(false);
        mic.setTextSize(18);
        mic.setTextColor(Color.WHITE);
        mic.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable micBg = new GradientDrawable();
        micBg.setColor(accent);
        micBg.setCornerRadius(dp(32));
        mic.setBackground(micBg);
        mic.setOnClickListener(v -> startListening());
        LinearLayout.LayoutParams micLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64));
        micLp.topMargin = dp(10);
        bottom.addView(mic, micLp);

        root.addView(bottom);
        return root;
    }

    private void render() {
        listBox.removeAllViews();
        int pending = 0, done = 0;
        for (Task t : tasks) { if (t.done) done++; else pending++; }
        countView.setText(pending == 0 ? "Nothing pending"
                : pending + (pending == 1 ? " task pending" : " tasks pending"));

        if (tasks.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No tasks yet.\n\nTap the mic below and say something like\n“Pay the electricity bill”.");
            empty.setTextColor(muted);
            empty.setTextSize(16);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(60), dp(16), dp(16));
            listBox.addView(empty);
            return;
        }

        if (pending > 0) addSection("Pending");
        for (int i = 0; i < tasks.size(); i++) if (!tasks.get(i).done) addRow(i);

        if (done > 0) {
            LinearLayout doneHead = new LinearLayout(this);
            doneHead.setOrientation(LinearLayout.HORIZONTAL);
            doneHead.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = sectionLabel("Done (" + done + ")");
            Button clear = new Button(this);
            clear.setText("Clear done");
            clear.setAllCaps(false);
            clear.setOnClickListener(v -> confirmClearDone());
            doneHead.addView(label, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            doneHead.addView(clear);
            listBox.addView(doneHead);
            for (int i = 0; i < tasks.size(); i++) if (tasks.get(i).done) addRow(i);
        }
    }

    private void addSection(String text) { listBox.addView(sectionLabel(text)); }

    private TextView sectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(muted);
        tv.setTextSize(14);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(6), dp(14), dp(6), dp(6));
        return tv;
    }

    private void addRow(final int index) {
        final Task t = tasks.get(index);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(10), dp(8), dp(14), dp(8));
        GradientDrawable rowBg = new GradientDrawable();
        rowBg.setColor(card);
        rowBg.setCornerRadius(dp(14));
        row.setBackground(rowBg);

        CheckBox cb = new CheckBox(this);
        cb.setText(t.text);
        cb.setTextSize(17);
        cb.setChecked(t.done);
        cb.setTextColor(t.done ? muted : ink);
        if (t.done) cb.setPaintFlags(cb.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        cb.setOnClickListener(v -> { t.done = !t.done; saveTasks(); render(); });
        cb.setOnLongClickListener(v -> { showEditDialog(index); return true; });

        TextView when = new TextView(this);
        when.setText(new SimpleDateFormat("d MMM, h:mm a", Locale.getDefault())
                .format(new Date(t.created)));
        when.setTextSize(12);
        when.setTextColor(muted);
        when.setPadding(dp(38), 0, 0, 0);

        row.addView(cb);
        row.addView(when);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        listBox.addView(row, lp);
    }

    // ---------- Actions ----------

    private void startListening() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag());
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Say your task");
        try {
            startActivityForResult(i, REQ_SPEECH);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this,
                    "No speech recognizer found. Install or enable the Google app, or type the task.",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_SPEECH || resultCode != RESULT_OK || data == null) return;
        ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (results == null || results.isEmpty()) return;
        addTask(results.get(0));
    }

    private void addTyped() {
        String s = input.getText().toString();
        if (addTask(s)) input.setText("");
    }

    private boolean addTask(String raw) {
        String s = raw == null ? "" : raw.trim();
        if (s.isEmpty()) return false;
        s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        tasks.add(0, new Task(s, false, System.currentTimeMillis()));
        saveTasks();
        render();
        Toast.makeText(this, "Added: " + s, Toast.LENGTH_SHORT).show();
        return true;
    }

    private void showEditDialog(final int index) {
        final Task t = tasks.get(index);
        final EditText edit = new EditText(this);
        edit.setText(t.text);
        edit.setSelection(t.text.length());
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        new AlertDialog.Builder(this)
                .setTitle("Edit task")
                .setView(edit)
                .setPositiveButton("Save", (d, w) -> {
                    String s = edit.getText().toString().trim();
                    if (!s.isEmpty()) { t.text = s; saveTasks(); render(); }
                })
                .setNegativeButton("Delete", (d, w) -> {
                    tasks.remove(index); saveTasks(); render();
                    Toast.makeText(this, "Task deleted", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Cancel", null)
                .show();
    }

    private void confirmClearDone() {
        new AlertDialog.Builder(this)
                .setMessage("Remove all completed tasks?")
                .setPositiveButton("Clear", (d, w) -> {
                    List<Task> keep = new ArrayList<>();
                    for (Task t : tasks) if (!t.done) keep.add(t);
                    tasks.clear(); tasks.addAll(keep);
                    saveTasks(); render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- Storage ----------

    private void loadTasks() {
        tasks.clear();
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(p.getString(KEY_TASKS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                tasks.add(new Task(o.getString("text"), o.optBoolean("done"),
                        o.optLong("created", System.currentTimeMillis())));
            }
        } catch (Exception ignored) { }
    }

    private void saveTasks() {
        JSONArray arr = new JSONArray();
        try {
            for (Task t : tasks) {
                JSONObject o = new JSONObject();
                o.put("text", t.text);
                o.put("done", t.done);
                o.put("created", t.created);
                arr.put(o);
            }
        } catch (Exception ignored) { }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_TASKS, arr.toString()).apply();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
