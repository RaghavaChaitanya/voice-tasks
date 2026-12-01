package com.raghava.voicetasks;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Voice Tasks: speak (English or Kannada) to add tasks with dates, urgency, categories
 * and reminders. Tap a task to edit it; tick the box to mark it done.
 */
public class MainActivity extends Activity {

    private static final int REQ_SPEECH = 42;
    private static final int REQ_NOTIF = 43;
    private static final int REQ_MIC = 44;

    private static final String[] FILTERS = {"All", "Today", "Upcoming", "Overdue", "Urgent",
            "In progress", "Done"};
    private static final String[] CATEGORIES = {"Work", "Personal", "Home", "Study", "Money", "Health"};
    private static final String[] URGENCY_NAMES = {"Low", "Medium", "High"};
    private static final String[] STATUS_NAMES = {"Pending", "In progress", "Done"};

    private List<Task> tasks = new ArrayList<>();
    private String filter = "All";
    private String lang = "en-IN";

    private LinearLayout header, listBox, filterRow, bottom, langRow;
    private TextView statsView;
    private Button micButton;
    private EditText input;
    private boolean night;
    private int accent, bg, card, ink, muted, line, red, amber, green;
    private int headerTop, bottomBase;
    private OfflineVoice offlineVoice;
    private boolean downloading = false;
    private String downloadStatus = "";
    private TextView downloadView; // progress text in the open download dialog, if any

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        accent = night ? Color.parseColor("#FF7A4D") : Color.parseColor("#E0572B");
        bg = night ? Color.parseColor("#121212") : Color.parseColor("#F6F2EF");
        card = night ? Color.parseColor("#1F1F1F") : Color.WHITE;
        ink = night ? Color.parseColor("#F2F2F2") : Color.parseColor("#1C1C1C");
        muted = night ? Color.parseColor("#9A9A9A") : Color.parseColor("#6F6F6F");
        line = night ? Color.parseColor("#3A3A3A") : Color.parseColor("#DDD6D1");
        red = night ? Color.parseColor("#FF6B6B") : Color.parseColor("#C62828");
        amber = night ? Color.parseColor("#FFC24D") : Color.parseColor("#B26A00");
        green = night ? Color.parseColor("#6FD08C") : Color.parseColor("#2E7D32");

        lang = TaskStore.getLang(this);
        offlineVoice = new OfflineVoice(this);
        if (TaskStore.getEngine(this).equals("offline")) offlineVoice.preload(lang);
        Reminders.createChannel(this);
        Reminders.rescheduleAll(this);
        setContentView(buildUi());
        setUpEdgeToEdge();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (offlineVoice != null && offlineVoice.isRecording()) offlineVoice.stop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        tasks = TaskStore.load(this); // a notification button may have changed tasks
        render();
    }

    // ================= Layout =================

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);

        // Header
        header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(night ? Color.parseColor("#1A1A1A") : accent);
        headerTop = dp(16);
        header.setPadding(dp(20), headerTop, dp(20), dp(14));
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Voice Tasks");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        titleRow.addView(title, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView gear = new TextView(this);
        gear.setText("⚙");
        gear.setTextSize(24);
        gear.setTextColor(Color.WHITE);
        gear.setGravity(Gravity.CENTER);
        gear.setContentDescription("Voice settings");
        gear.setMinWidth(dp(44));
        gear.setMinHeight(dp(44));
        gear.setOnClickListener(v -> showVoiceSettings());
        titleRow.addView(gear);
        statsView = new TextView(this);
        statsView.setTextSize(14);
        statsView.setTextColor(Color.parseColor("#FFE3D8"));
        statsView.setPadding(0, dp(2), 0, 0);
        header.addView(titleRow);
        header.addView(statsView);
        root.addView(header);

        // Filter chips
        HorizontalScrollView fs = new HorizontalScrollView(this);
        fs.setHorizontalScrollBarEnabled(false);
        filterRow = new LinearLayout(this);
        filterRow.setPadding(dp(12), dp(10), dp(12), dp(4));
        fs.addView(filterRow);
        root.addView(fs);

        // Task list
        ScrollView scroll = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(12), dp(6), dp(12), dp(12));
        scroll.addView(listBox);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom bar
        bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottomBase = dp(12);
        bottom.setPadding(dp(16), dp(8), dp(16), bottomBase);
        bottom.setBackgroundColor(card);

        LinearLayout typeRow = new LinearLayout(this);
        typeRow.setGravity(Gravity.CENTER_VERTICAL);
        input = new EditText(this);
        input.setHint("Type a task… e.g. Pay bill tomorrow 5 pm urgent");
        input.setTextColor(ink);
        input.setHintTextColor(muted);
        input.setTextSize(15);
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
        add.setAllCaps(false);
        add.setOnClickListener(v -> addTyped());
        typeRow.addView(input, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        typeRow.addView(add);
        bottom.addView(typeRow);

        LinearLayout micRow = new LinearLayout(this);
        micRow.setGravity(Gravity.CENTER_VERTICAL);
        micRow.setPadding(0, dp(8), 0, 0);
        langRow = new LinearLayout(this);
        langRow.setGravity(Gravity.CENTER_VERTICAL);
        micRow.addView(langRow);
        micButton = new Button(this);
        micButton.setAllCaps(false);
        micButton.setTextSize(17);
        micButton.setTextColor(Color.WHITE);
        micButton.setTypeface(Typeface.DEFAULT_BOLD);
        micButton.setStateListAnimator(null);
        micButton.setBackground(rounded(accent, 0, dp(28)));
        micButton.setOnClickListener(v -> onMicTap());
        LinearLayout.LayoutParams micLp = new LinearLayout.LayoutParams(0, dp(56), 1f);
        micLp.leftMargin = dp(10);
        micRow.addView(micButton, micLp);
        bottom.addView(micRow);
        root.addView(bottom);

        renderLangToggle();
        return root;
    }

    /** Android 15 draws apps behind the status and navigation bars; pad for them. */
    private void setUpEdgeToEdge() {
        if (Build.VERSION.SDK_INT < 30) return;
        getWindow().setDecorFitsSystemWindows(false);
        if (Build.VERSION.SDK_INT < 35) {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
        }
        WindowInsetsController ic = getWindow().getInsetsController();
        if (ic != null) {
            int lightNav = night ? 0 : WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            ic.setSystemBarsAppearance(lightNav,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        }
        View root = findViewById(android.R.id.content);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsets.Type.ime());
            v.setPadding(bars.left, 0, bars.right, 0);
            header.setPadding(dp(20), headerTop + bars.top, dp(20), dp(14));
            bottom.setPadding(dp(16), dp(8), dp(16), bottomBase + Math.max(bars.bottom, ime.bottom));
            return WindowInsets.CONSUMED;
        });
        root.requestApplyInsets();
    }

    private void renderLangToggle() {
        langRow.removeAllViews();
        langRow.addView(chip("EN", lang.startsWith("en"), accent, v -> setLang("en-IN")));
        View gap = new View(this);
        langRow.addView(gap, new LinearLayout.LayoutParams(dp(6), 1));
        langRow.addView(chip("ಕನ್ನಡ", lang.startsWith("kn"), accent, v -> setLang("kn-IN")));
        setMicIdle();
    }

    private void setLang(String l) {
        if (offlineVoice != null && offlineVoice.isRecording()) return;
        lang = l;
        TaskStore.setLang(this, l);
        renderLangToggle();
        if (TaskStore.getEngine(this).equals("offline")) offlineVoice.preload(lang);
    }

    private void setMicIdle() {
        micButton.setEnabled(true);
        micButton.setAlpha(1f);
        micButton.setBackground(rounded(accent, 0, dp(28)));
        micButton.setText(lang.startsWith("kn") ? "🎤  ಕೆಲಸ ಹೇಳಿ" : "🎤  Speak a task");
    }

    // ================= Voice =================

    private void onMicTap() {
        if (offlineVoice.isRecording()) { offlineVoice.stop(); return; }
        if (!TaskStore.getEngine(this).equals("offline")) { startListening(); return; }
        ModelManager.Model m = ModelManager.forLang(lang);
        if (!ModelManager.isReady(this, m)) {
            if (downloading) { showDownloadDialog(); return; }
            new AlertDialog.Builder(this)
                    .setTitle("Download " + m.label + " voice model?")
                    .setMessage("Offline voice needs a one-time download of " + m.sizeLabel
                            + ". After that, speech is understood on your phone: free, no limits, "
                            + "works without internet. Wi-Fi recommended.")
                    .setPositiveButton("Download", (d, w) -> startDownload(m))
                    .setNeutralButton("Use Google voice now", (d, w) -> startListening())
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        startOffline();
    }

    private void startOffline() {
        final boolean kn = lang.startsWith("kn");
        offlineVoice.listen(lang, new OfflineVoice.Listener() {
            @Override public void onListening() {
                micButton.setBackground(rounded(red, 0, dp(28)));
                micButton.setText(kn ? "●  ಕೇಳುತ್ತಿದೆ… ಮುಗಿದಾಗ ಒತ್ತಿ" : "●  Listening… tap when done");
            }
            @Override public void onLevel(float level) {
                micButton.setAlpha(0.65f + 0.35f * level);
            }
            @Override public void onProcessing() {
                micButton.setAlpha(1f);
                micButton.setEnabled(false);
                micButton.setBackground(rounded(muted, 0, dp(28)));
                micButton.setText(kn ? "ಅರ್ಥ ಮಾಡಿಕೊಳ್ಳುತ್ತಿದೆ…" : "Understanding…");
            }
            @Override public void onResult(String text) {
                setMicIdle();
                if (text.isEmpty()) {
                    Toast.makeText(MainActivity.this, kn ? "ಏನೂ ಕೇಳಿಸಲಿಲ್ಲ. ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ."
                            : "Didn't catch that. Try again, a little closer to the phone.",
                            Toast.LENGTH_SHORT).show();
                } else {
                    addTask(text);
                }
            }
            @Override public void onError(String message) {
                setMicIdle();
                Toast.makeText(MainActivity.this, "Voice error: " + message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void startDownload(final ModelManager.Model m) {
        if (downloading) { showDownloadDialog(); return; }
        downloading = true;
        downloadStatus = "Starting " + m.label + " download…";
        showDownloadDialog();
        new Thread(() -> {
            try {
                ModelManager.download(this, m, (done, total) -> {
                    long t = total > 0 ? total : (m == ModelManager.KANNADA ? 197_595_728L : 174_610_057L);
                    int pct = (int) Math.min(100, done * 100 / t);
                    downloadStatus = m.label + " model: " + pct + "%  (" + (done >> 20) + " of " + (t >> 20) + " MB)";
                    runOnUiThread(() -> { if (downloadView != null) downloadView.setText(downloadStatus); });
                });
                runOnUiThread(() -> {
                    downloading = false;
                    downloadStatus = "";
                    if (downloadView != null) downloadView.setText(m.label + " model ready ✓  Tap the mic and speak.");
                    Toast.makeText(this, m.label + " voice model ready", Toast.LENGTH_SHORT).show();
                    offlineVoice.preload(lang);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    downloading = false;
                    downloadStatus = "";
                    String msg = "Download failed: " + e.getMessage() + ". Check your internet and try again.";
                    if (downloadView != null) downloadView.setText(msg);
                    else Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                });
            }
        }, "model-download").start();
    }

    private void showDownloadDialog() {
        TextView tv = new TextView(this);
        tv.setText(downloadStatus);
        tv.setTextSize(16);
        tv.setPadding(dp(24), dp(16), dp(24), dp(8));
        downloadView = tv;
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("Voice model")
                .setView(tv)
                .setMessage("Keep the app open until it finishes.")
                .setPositiveButton("Hide", null)
                .create();
        d.setOnDismissListener(x -> { if (downloadView == tv) downloadView = null; });
        d.show();
    }

    private void showVoiceSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        final AlertDialog[] dlg = new AlertDialog[1];

        box.addView(fieldLabel("Speech recognition"));
        LinearLayout engRow = new LinearLayout(this);
        String engine = TaskStore.getEngine(this);
        engRow.addView(spaced(chip("Offline (on phone)", engine.equals("offline"), accent, v -> {
            TaskStore.setEngine(this, "offline");
            offlineVoice.preload(lang);
            dlg[0].dismiss();
            showVoiceSettings();
        })));
        engRow.addView(spaced(chip("Google voice", engine.equals("google"), accent, v -> {
            TaskStore.setEngine(this, "google");
            offlineVoice.unload();
            dlg[0].dismiss();
            showVoiceSettings();
        })));
        box.addView(engRow);
        TextView note = new TextView(this);
        note.setText(engine.equals("offline")
                ? "Private and free, with no limits. Works without internet once the model is downloaded."
                : "Uses your phone's Google speech service. Needs internet for best results.");
        note.setTextColor(muted);
        note.setTextSize(13);
        note.setPadding(0, dp(6), 0, 0);
        box.addView(note);

        box.addView(fieldLabel("Offline voice models"));
        for (ModelManager.Model m : new ModelManager.Model[]{ModelManager.KANNADA, ModelManager.ENGLISH}) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            boolean ready = ModelManager.isReady(this, m);
            TextView name = new TextView(this);
            name.setText(m.label + " · " + m.sizeLabel + (ready ? "  ✓ ready" : ""));
            name.setTextColor(ink);
            name.setTextSize(15);
            row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            Button b = new Button(this);
            b.setAllCaps(false);
            if (ready) {
                b.setText("Delete");
                b.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setMessage("Delete the " + m.label + " voice model? You can download it again later.")
                        .setPositiveButton("Delete", (d2, w2) -> {
                            offlineVoice.unload();
                            ModelManager.delete(this, m);
                            dlg[0].dismiss();
                            showVoiceSettings();
                        })
                        .setNegativeButton("Cancel", null)
                        .show());
            } else {
                b.setText(downloading ? "Downloading…" : "Download");
                b.setOnClickListener(v -> { dlg[0].dismiss(); startDownload(m); });
            }
            row.addView(b);
            box.addView(row);
        }
        TextView credit = new TextView(this);
        credit.setText("Models: AI4Bharat IndicConformer (Kannada, MIT licence) and NVIDIA NeMo "
                + "Fast Conformer (English, CC-BY-4.0), run with sherpa-onnx.");
        credit.setTextColor(muted);
        credit.setTextSize(12);
        credit.setPadding(0, dp(12), 0, 0);
        box.addView(credit);

        dlg[0] = new AlertDialog.Builder(this)
                .setTitle("Voice settings")
                .setView(sv)
                .setPositiveButton("Done", null)
                .create();
        dlg[0].show();
    }

    // ================= List =================

    private void render() {
        // Stats
        long now = System.currentTimeMillis();
        int open = 0, overdue = 0, today = 0, doneWeek = 0;
        long weekStart = startOfWeek();
        for (Task t : tasks) {
            if (t.isDone()) {
                if (t.doneAt >= weekStart) doneWeek++;
                continue;
            }
            open++;
            if (isOverdue(t, now)) overdue++;
            else if (t.due != 0 && dayDiff(t.due) == 0) today++;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(open == 0 ? "Nothing pending" : open + " pending");
        if (overdue > 0) sb.append(" · ").append(overdue).append(" overdue");
        if (today > 0) sb.append(" · ").append(today).append(" due today");
        sb.append(" · ").append(doneWeek).append(" done this week");
        statsView.setText(sb);

        // Filter chips
        filterRow.removeAllViews();
        for (String f : FILTERS) {
            int count = countFor(f, now);
            String label = f.equals("All") ? f : f + (count > 0 ? " " + count : "");
            int color = f.equals("Overdue") && count > 0 ? red : accent;
            TextView c = chip(label, f.equals(filter), color, v -> { filter = f; render(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            filterRow.addView(c, lp);
        }

        // Rows
        listBox.removeAllViews();
        List<Task> active = new ArrayList<>(), done = new ArrayList<>();
        for (Task t : tasks) {
            if (!matches(t, filter, now)) continue;
            if (t.isDone()) done.add(t); else active.add(t);
        }
        Collections.sort(active, (a, b) -> compareActive(a, b, now));
        Collections.sort(done, (a, b) -> Long.compare(b.doneAt, a.doneAt));

        if (active.isEmpty() && done.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(tasks.isEmpty()
                    ? "No tasks yet.\n\nTap the mic and say something like\n“Pay the electricity bill tomorrow at 5 pm, urgent”\nor in Kannada: “ನಾಳೆ ಸಂಜೆ 6 ಗಂಟೆಗೆ ಬ್ಯಾಂಕ್‌ಗೆ ಹೋಗು”."
                    : "Nothing here.");
            empty.setTextColor(muted);
            empty.setTextSize(15);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(48), dp(16), dp(16));
            listBox.addView(empty);
            return;
        }
        for (Task t : active) addRow(t, now);

        if (!done.isEmpty()) {
            LinearLayout doneHead = new LinearLayout(this);
            doneHead.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = sectionLabel("Done (" + done.size() + ")");
            Button clear = new Button(this);
            clear.setText("Clear done");
            clear.setAllCaps(false);
            clear.setOnClickListener(v -> confirmClearDone());
            doneHead.addView(label, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            doneHead.addView(clear);
            listBox.addView(doneHead);
            int limit = filter.equals("Done") ? done.size() : Math.min(done.size(), 15);
            for (int i = 0; i < limit; i++) addRow(done.get(i), now);
        }
    }

    private int countFor(String f, long now) {
        if (f.equals("All")) return 0;
        int n = 0;
        for (Task t : tasks) if (matches(t, f, now) && (f.equals("Done") || !t.isDone())) n++;
        return n;
    }

    private boolean matches(Task t, String f, long now) {
        switch (f) {
            case "Today": return !t.isDone() && t.due != 0 && dayDiff(t.due) <= 0;
            case "Upcoming": return !t.isDone() && t.due != 0 && dayDiff(t.due) > 0;
            case "Overdue": return isOverdue(t, now);
            case "Urgent": return !t.isDone() && t.urgency == Task.URGENCY_HIGH;
            case "In progress": return t.status == Task.STATUS_IN_PROGRESS;
            case "Done": return t.isDone();
            default: return true;
        }
    }

    /** Overdue first, then soonest due, then most urgent, then newest. */
    private int compareActive(Task a, Task b, long now) {
        boolean oa = isOverdue(a, now), ob = isOverdue(b, now);
        if (oa != ob) return oa ? -1 : 1;
        if (a.due != 0 || b.due != 0) {
            if (a.due == 0) return 1;
            if (b.due == 0) return -1;
            long da = dayDiff(a.due), db = dayDiff(b.due);
            if (da != db) return Long.compare(da, db);
        }
        if (a.urgency != b.urgency) return b.urgency - a.urgency;
        if (a.due != b.due) return Long.compare(a.due, b.due);
        return Long.compare(b.created, a.created);
    }

    private void addRow(final Task t, long now) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(10), dp(14), dp(10));
        int stripe = t.isDone() ? line : t.urgency == Task.URGENCY_HIGH ? red
                : t.urgency == Task.URGENCY_MEDIUM ? amber : green;
        row.setBackground(rounded(card, 0, dp(14)));
        row.setOnClickListener(v -> showEditor(t, false));

        View bar = new View(this);
        bar.setBackground(rounded(stripe, 0, dp(2)));
        row.addView(bar, new LinearLayout.LayoutParams(dp(4), dp(40)));

        CheckBox cb = new CheckBox(this);
        cb.setChecked(t.isDone());
        cb.setOnClickListener(v -> {
            if (t.isDone()) { t.status = Task.STATUS_PENDING; t.doneAt = 0; Reminders.schedule(this, t); }
            else { t.status = Task.STATUS_DONE; t.doneAt = System.currentTimeMillis(); Reminders.cancel(this, t); }
            save();
            render();
        });
        row.addView(cb);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(t.text);
        title.setTextSize(16);
        title.setTextColor(t.isDone() ? muted : ink);
        if (t.isDone()) title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        col.addView(title);

        LinearLayout meta = new LinearLayout(this);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.setPadding(0, dp(4), 0, 0);
        if (t.isDone()) {
            meta.addView(metaText("Completed " + fmt(t.doneAt, "d MMM, h:mm a"), muted));
        } else {
            if (t.urgency == Task.URGENCY_HIGH) meta.addView(pill("Urgent", red));
            else if (t.urgency == Task.URGENCY_LOW) meta.addView(pill("Low", green));
            if (t.status == Task.STATUS_IN_PROGRESS) meta.addView(pill("In progress", accent));
            String due = dueLabel(t);
            if (!due.isEmpty()) meta.addView(metaText((t.remind ? "🔔 " : "") + due,
                    isOverdue(t, now) ? red : muted));
            if (!t.category.isEmpty()) meta.addView(metaText(t.category, muted));
        }
        if (meta.getChildCount() > 0) col.addView(meta);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        listBox.addView(row, lp);
    }

    // ================= Adding =================

    private void startListening() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang);
        i.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT,
                lang.startsWith("kn") ? "ನಿಮ್ಮ ಕೆಲಸವನ್ನು ಹೇಳಿ" : "Say your task");
        try {
            startActivityForResult(i, REQ_SPEECH);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this,
                    "No speech recognizer found. Enable the Google app, or type the task.",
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
        if (addTask(input.getText().toString())) input.setText("");
    }

    private boolean addTask(String raw) {
        if (raw == null || raw.trim().isEmpty()) return false;
        SmartParser.Result p = SmartParser.parse(raw);
        Task t = new Task();
        t.created = System.currentTimeMillis();
        t.id = t.created;
        t.text = p.title;
        t.due = p.due;
        t.hasTime = p.hasTime;
        t.urgency = p.urgency >= 0 ? p.urgency : Task.URGENCY_MEDIUM;
        t.remind = p.hasTime; // a spoken time means "remind me then"
        tasks.add(t);
        save();
        if (t.remind) { ensureReminderPermissions(); Reminders.schedule(this, t); }
        if (!filter.equals("All") && !matches(t, filter, System.currentTimeMillis())) filter = "All";
        render();

        StringBuilder msg = new StringBuilder("Added");
        String due = dueLabel(t);
        if (!due.isEmpty()) msg.append(" · ").append(due);
        if (t.urgency == Task.URGENCY_HIGH) msg.append(" · Urgent");
        if (t.remind) msg.append(" · reminder on");
        msg.append(". Tap the task to edit.");
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        return true;
    }

    // ================= Editor =================

    private void showEditor(final Task t, boolean isNew) {
        final Task e = new Task(); // working copy
        e.text = t.text; e.status = t.status; e.urgency = t.urgency; e.category = t.category;
        e.due = t.due; e.hasTime = t.hasTime; e.remind = t.remind;

        ScrollView sv = new ScrollView(this);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));
        sv.addView(box);

        final EditText text = new EditText(this);
        text.setText(e.text);
        text.setTextSize(17);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        box.addView(text);

        final LinearLayout statusRow = new LinearLayout(this);
        final LinearLayout urgRow = new LinearLayout(this);
        final LinearLayout catRow = new LinearLayout(this);
        final Button dateBtn = new Button(this);
        final Button timeBtn = new Button(this);
        final Switch remind = new Switch(this);

        final Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            statusRow.removeAllViews();
            for (int i = 0; i < 3; i++) {
                final int s = i;
                statusRow.addView(spaced(chip(STATUS_NAMES[i], e.status == i, accent,
                        v -> { e.status = s; refresh[0].run(); })));
            }
            urgRow.removeAllViews();
            int[] colors = {green, amber, red};
            for (int i = 0; i < 3; i++) {
                final int u = i;
                urgRow.addView(spaced(chip(URGENCY_NAMES[i], e.urgency == i, colors[i],
                        v -> { e.urgency = u; refresh[0].run(); })));
            }
            catRow.removeAllViews();
            catRow.addView(spaced(chip("None", e.category.isEmpty(), accent,
                    v -> { e.category = ""; refresh[0].run(); })));
            for (String c : CATEGORIES) {
                catRow.addView(spaced(chip(c, c.equals(e.category), accent,
                        v -> { e.category = c; refresh[0].run(); })));
            }
            dateBtn.setText(e.due == 0 ? "Set date" : fmt(e.due, "EEE, d MMM yyyy"));
            timeBtn.setText(e.due != 0 && e.hasTime ? fmt(e.due, "h:mm a") : "Set time");
            timeBtn.setEnabled(e.due != 0);
            remind.setEnabled(e.due != 0);
            remind.setChecked(e.remind && e.due != 0);
            remind.setText(e.due == 0 ? "Remind me (set a date first)"
                    : e.hasTime ? "Remind me at " + fmt(e.due, "h:mm a")
                    : "Remind me at 9:00 AM that day");
        };

        box.addView(fieldLabel("Status"));
        box.addView(statusRow);
        box.addView(fieldLabel("Urgency"));
        box.addView(urgRow);
        box.addView(fieldLabel("Category"));
        HorizontalScrollView cs = new HorizontalScrollView(this);
        cs.setHorizontalScrollBarEnabled(false);
        cs.addView(catRow);
        box.addView(cs);

        box.addView(fieldLabel("Due"));
        LinearLayout dueRow = new LinearLayout(this);
        dateBtn.setAllCaps(false);
        timeBtn.setAllCaps(false);
        Button clearDue = new Button(this);
        clearDue.setText("Clear");
        clearDue.setAllCaps(false);
        dueRow.addView(dateBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f));
        dueRow.addView(timeBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        dueRow.addView(clearDue);
        box.addView(dueRow);

        LinearLayout quick = new LinearLayout(this);
        String[] quickNames = {"Today", "Tomorrow", "Next week"};
        int[] quickDays = {0, 1, 7};
        for (int i = 0; i < 3; i++) {
            final int d = quickDays[i];
            quick.addView(spaced(chip(quickNames[i], false, accent, v -> {
                Calendar c = Calendar.getInstance();
                if (e.due != 0) {
                    Calendar old = Calendar.getInstance();
                    old.setTimeInMillis(e.due);
                    c.set(Calendar.HOUR_OF_DAY, old.get(Calendar.HOUR_OF_DAY));
                    c.set(Calendar.MINUTE, old.get(Calendar.MINUTE));
                } else {
                    c.set(Calendar.HOUR_OF_DAY, 0);
                    c.set(Calendar.MINUTE, 0);
                }
                c.set(Calendar.SECOND, 0);
                c.set(Calendar.MILLISECOND, 0);
                c.add(Calendar.DAY_OF_YEAR, d);
                e.due = c.getTimeInMillis();
                refresh[0].run();
            })));
        }
        quick.setPadding(0, dp(4), 0, 0);
        box.addView(quick);

        dateBtn.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            if (e.due != 0) c.setTimeInMillis(e.due);
            new DatePickerDialog(this, (dp, y, m, d) -> {
                Calendar n = Calendar.getInstance();
                if (e.due != 0) n.setTimeInMillis(e.due);
                else { n.set(Calendar.HOUR_OF_DAY, 0); n.set(Calendar.MINUTE, 0); }
                n.set(Calendar.SECOND, 0);
                n.set(Calendar.MILLISECOND, 0);
                n.set(y, m, d);
                e.due = n.getTimeInMillis();
                refresh[0].run();
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        timeBtn.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(e.due);
            int h = e.hasTime ? c.get(Calendar.HOUR_OF_DAY) : 9;
            int m = e.hasTime ? c.get(Calendar.MINUTE) : 0;
            new TimePickerDialog(this, (tp, hh, mm) -> {
                Calendar n = Calendar.getInstance();
                n.setTimeInMillis(e.due);
                n.set(Calendar.HOUR_OF_DAY, hh);
                n.set(Calendar.MINUTE, mm);
                e.due = n.getTimeInMillis();
                e.hasTime = true;
                e.remind = true;
                refresh[0].run();
            }, h, m, false).show();
        });
        clearDue.setOnClickListener(v -> { e.due = 0; e.hasTime = false; e.remind = false; refresh[0].run(); });

        remind.setPadding(0, dp(12), 0, dp(4));
        remind.setTextSize(15);
        remind.setOnClickListener(v -> e.remind = remind.isChecked());
        box.addView(remind);

        if (t.created > 0) {
            TextView info = new TextView(this);
            info.setText("Added " + fmt(t.created, "d MMM yyyy, h:mm a")
                    + (t.isDone() && t.doneAt > 0 ? "\nCompleted " + fmt(t.doneAt, "d MMM yyyy, h:mm a") : ""));
            info.setTextSize(12);
            info.setTextColor(muted);
            info.setPadding(0, dp(10), 0, 0);
            box.addView(info);
        }
        refresh[0].run();

        new AlertDialog.Builder(this)
                .setTitle("Edit task")
                .setView(sv)
                .setPositiveButton("Save", (d, w) -> {
                    String s = text.getText().toString().trim();
                    if (!s.isEmpty()) t.text = s;
                    boolean wasDone = t.isDone();
                    t.status = e.status; t.urgency = e.urgency; t.category = e.category;
                    t.due = e.due; t.hasTime = e.hasTime; t.remind = e.remind && e.due != 0;
                    if (t.isDone() && !wasDone) t.doneAt = System.currentTimeMillis();
                    if (!t.isDone()) t.doneAt = 0;
                    save();
                    if (t.remind && !t.isDone()) {
                        ensureReminderPermissions();
                        Reminders.schedule(this, t);
                        if (Reminders.fireTime(t) <= System.currentTimeMillis())
                            Toast.makeText(this, "That reminder time has already passed.", Toast.LENGTH_SHORT).show();
                    } else {
                        Reminders.cancel(this, t);
                    }
                    render();
                })
                .setNegativeButton("Delete", (d, w) -> {
                    Reminders.cancel(this, t);
                    tasks.remove(t);
                    save();
                    render();
                    Toast.makeText(this, "Task deleted", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Cancel", null)
                .show();
    }

    private void confirmClearDone() {
        new AlertDialog.Builder(this)
                .setMessage("Remove all completed tasks? This can't be undone.")
                .setPositiveButton("Clear", (d, w) -> {
                    List<Task> keep = new ArrayList<>();
                    for (Task t : tasks) if (!t.isDone()) keep.add(t);
                    tasks = keep;
                    save();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ================= Permissions =================

    private void ensureReminderPermissions() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
            return;
        }
        SharedPreferences p = getSharedPreferences("voice_tasks", MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= 31 && !Reminders.canExact(this)
                && !p.getBoolean("asked_exact", false)) {
            p.edit().putBoolean("asked_exact", true).apply();
            new AlertDialog.Builder(this)
                    .setTitle("On-time reminders")
                    .setMessage("To ring exactly at the reminder time, allow Voice Tasks under "
                            + "“Alarms & reminders”. Without it, reminders can be a few minutes late.")
                    .setPositiveButton("Open settings", (d, w) -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception ignored) { }
                    })
                    .setNegativeButton("Not now", null)
                    .show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_MIC) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startOffline();
            else Toast.makeText(this, "Voice input needs microphone permission.", Toast.LENGTH_LONG).show();
            return;
        }
        if (requestCode == REQ_NOTIF) {
            if (results.length > 0 && results[0] != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Reminders need notification permission.", Toast.LENGTH_LONG).show();
            } else {
                ensureReminderPermissions(); // next: exact alarms
            }
        }
    }

    // ================= Helpers =================

    private void save() {
        TaskStore.save(this, tasks);
    }

    private boolean isOverdue(Task t, long now) {
        if (t.isDone() || t.due == 0) return false;
        if (t.hasTime) return t.due < now;
        return dayDiff(t.due) < 0;
    }

    /** Days from today to the given time: 0 today, 1 tomorrow, -1 yesterday. */
    private long dayDiff(long when) {
        Calendar a = Calendar.getInstance();
        a.set(Calendar.HOUR_OF_DAY, 12); a.set(Calendar.MINUTE, 0);
        a.set(Calendar.SECOND, 0); a.set(Calendar.MILLISECOND, 0);
        Calendar b = Calendar.getInstance();
        b.setTimeInMillis(when);
        b.set(Calendar.HOUR_OF_DAY, 12); b.set(Calendar.MINUTE, 0);
        b.set(Calendar.SECOND, 0); b.set(Calendar.MILLISECOND, 0);
        return Math.round((b.getTimeInMillis() - a.getTimeInMillis()) / 86400000.0);
    }

    private long startOfWeek() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        int dow = c.get(Calendar.DAY_OF_WEEK); // Sunday = 1
        int back = (dow + 5) % 7;              // days since Monday
        c.add(Calendar.DAY_OF_YEAR, -back);
        return c.getTimeInMillis();
    }

    private String dueLabel(Task t) {
        if (t.due == 0) return "";
        long d = dayDiff(t.due);
        String day;
        if (d == 0) day = "Today";
        else if (d == 1) day = "Tomorrow";
        else if (d == -1) day = "Yesterday";
        else if (d > 1 && d < 7) day = fmt(t.due, "EEEE");
        else day = fmt(t.due, "d MMM");
        String s = t.hasTime ? day + ", " + fmt(t.due, "h:mm a") : day;
        return isOverdue(t, System.currentTimeMillis()) ? "Overdue · " + s : s;
    }

    private String fmt(long when, String pattern) {
        return new SimpleDateFormat(pattern, Locale.ENGLISH).format(new Date(when));
    }

    private TextView chip(String text, boolean selected, int color, View.OnClickListener click) {
        TextView c = new TextView(this);
        c.setText(text);
        c.setTextSize(14);
        c.setGravity(Gravity.CENTER);
        c.setMinHeight(dp(36));
        c.setPadding(dp(14), dp(6), dp(14), dp(6));
        c.setTextColor(selected ? Color.WHITE : ink);
        c.setBackground(selected ? rounded(color, 0, dp(18)) : rounded(Color.TRANSPARENT, line, dp(18)));
        c.setOnClickListener(click);
        return c;
    }

    private View spaced(View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        v.setLayoutParams(lp);
        return v;
    }

    private TextView pill(String text, int color) {
        TextView p = new TextView(this);
        p.setText(text);
        p.setTextSize(12);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextColor(color);
        p.setPadding(dp(8), dp(1), dp(8), dp(1));
        p.setBackground(rounded(Color.TRANSPARENT, color, dp(10)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        p.setLayoutParams(lp);
        return p;
    }

    private TextView metaText(String text, int color) {
        TextView m = new TextView(this);
        m.setText(text);
        m.setTextSize(13);
        m.setTextColor(color);
        m.setSingleLine(true);
        m.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(10);
        m.setLayoutParams(lp);
        return m;
    }

    private TextView sectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(muted);
        tv.setTextSize(14);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(6), dp(12), dp(6), dp(6));
        return tv;
    }

    private TextView fieldLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(muted);
        tv.setPadding(0, dp(14), 0, dp(6));
        return tv;
    }

    private GradientDrawable rounded(int fill, int stroke, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
