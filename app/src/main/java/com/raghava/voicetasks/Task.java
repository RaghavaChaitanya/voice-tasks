package com.raghava.voicetasks;

import org.json.JSONObject;

/** One task. Times are epoch millis; 0 means "not set". */
public class Task {
    public static final int STATUS_PENDING = 0;
    public static final int STATUS_IN_PROGRESS = 1;
    public static final int STATUS_DONE = 2;

    public static final int URGENCY_LOW = 0;
    public static final int URGENCY_MEDIUM = 1;
    public static final int URGENCY_HIGH = 2;

    public long id;
    public String text = "";
    public int status = STATUS_PENDING;
    public int urgency = URGENCY_MEDIUM;
    public String category = "";
    /** Due date/time. If hasTime is false, only the date part matters. */
    public long due = 0;
    public boolean hasTime = false;
    public boolean remind = false;
    public long created;
    public long doneAt = 0;

    public boolean isDone() { return status == STATUS_DONE; }

    public JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("text", text);
        o.put("status", status);
        o.put("urgency", urgency);
        o.put("category", category);
        o.put("due", due);
        o.put("hasTime", hasTime);
        o.put("remind", remind);
        o.put("created", created);
        o.put("doneAt", doneAt);
        return o;
    }

    public static Task fromJson(JSONObject o) {
        Task t = new Task();
        t.created = o.optLong("created", System.currentTimeMillis());
        t.id = o.optLong("id", t.created);
        t.text = o.optString("text", "");
        if (o.has("status")) t.status = o.optInt("status", STATUS_PENDING);
        else t.status = o.optBoolean("done") ? STATUS_DONE : STATUS_PENDING; // v1.0 data
        t.urgency = o.optInt("urgency", URGENCY_MEDIUM);
        t.category = o.optString("category", "");
        t.due = o.optLong("due", 0);
        t.hasTime = o.optBoolean("hasTime", false);
        t.remind = o.optBoolean("remind", false);
        t.doneAt = o.optLong("doneAt", 0);
        return t;
    }
}
