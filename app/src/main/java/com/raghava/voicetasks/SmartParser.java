package com.raghava.voicetasks;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Picks dates, times and urgency out of a spoken or typed task, in English or Kannada.
 * Examples: "Pay electricity bill tomorrow at 5 pm urgent",
 *           "ನಾಳೆ ಸಂಜೆ 6 ಗಂಟೆಗೆ ಅಮ್ಮನಿಗೆ ಫೋನ್ ಮಾಡು".
 * English keywords are removed from the title; Kannada text is kept as spoken.
 */
public final class SmartParser {

    public static class Result {
        public String title;
        public long due = 0;        // 0 = no date found
        public boolean hasTime = false;
        public int urgency = -1;    // -1 = not mentioned
    }

    private SmartParser() { }

    private static final String[] EN_DAYS = {"sunday", "monday", "tuesday", "wednesday",
            "thursday", "friday", "saturday"};
    private static final String[] KN_DAYS = {"ಭಾನುವಾರ", "ಸೋಮವಾರ", "ಮಂಗಳವಾರ", "ಬುಧವಾರ",
            "ಗುರುವಾರ", "ಶುಕ್ರವಾರ", "ಶನಿವಾರ"};

    private static final Pattern EN_TIME = Pattern.compile(
            "\\b(?:at|by|@)?\\s*(\\d{1,2})(?:[:.](\\d{2}))?\\s*(a\\.?\\s?m\\.?|p\\.?\\s?m\\.?)(?=\\s|$|[,.!?])",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern EN_TIME_24 = Pattern.compile(
            "\\b(?:at|by)\\s+(\\d{1,2})[:.](\\d{2})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern KN_TIME = Pattern.compile(
            "(\\d{1,2})(?:[:.](\\d{2}))?\\s*(?:ಗಂಟೆ|ಕ್ಕೆ|ಕೆ)");

    public static Result parse(String input) {
        Result r = new Result();
        String s = normaliseDigits(input == null ? "" : input.trim());
        String lower = s.toLowerCase(Locale.ENGLISH);
        Calendar now = Calendar.getInstance();
        Calendar day = null;   // the date, if any
        int hour = -1, minute = 0;

        // ----- Day -----
        if (has(lower, "day after tomorrow") || s.contains("ನಾಡಿದ್ದು")) {
            day = addDays(now, 2);
            s = strip(s, "day after tomorrow");
        } else if (has(lower, "tomorrow") || s.contains("ನಾಳೆ")) {
            day = addDays(now, 1);
            s = strip(s, "tomorrow");
        } else if (has(lower, "tonight")) {
            day = addDays(now, 0);
            hour = 20;
            s = strip(s, "tonight");
        } else if (has(lower, "today") || s.contains("ಇಂದು") || s.contains("ಇವತ್ತು")) {
            day = addDays(now, 0);
            s = strip(s, "today");
        } else if (has(lower, "next week") || s.contains("ಮುಂದಿನ ವಾರ")) {
            day = addDays(now, 7);
            s = strip(s, "next week");
        } else {
            for (int i = 0; i < 7; i++) {
                if (has(lower, EN_DAYS[i]) || s.contains(KN_DAYS[i])) {
                    int today = now.get(Calendar.DAY_OF_WEEK) - 1; // 0 = Sunday
                    int diff = (i - today + 7) % 7;
                    if (diff == 0) diff = 7;
                    day = addDays(now, diff);
                    s = strip(s, "on " + EN_DAYS[i]);
                    s = strip(s, "this " + EN_DAYS[i]);
                    s = strip(s, "next " + EN_DAYS[i]);
                    s = strip(s, EN_DAYS[i]);
                    break;
                }
            }
        }

        // ----- Time -----
        Matcher m = EN_TIME.matcher(s);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            boolean pm = m.group(3).toLowerCase(Locale.ENGLISH).startsWith("p");
            if (h >= 1 && h <= 12 && min < 60) {
                hour = (h % 12) + (pm ? 12 : 0);
                minute = min;
                s = (s.substring(0, m.start()) + " " + s.substring(m.end()));
            }
        } else {
            Matcher m24 = EN_TIME_24.matcher(s);
            if (m24.find()) {
                int h = Integer.parseInt(m24.group(1));
                int min = Integer.parseInt(m24.group(2));
                if (h < 24 && min < 60) {
                    hour = h; minute = min;
                    s = (s.substring(0, m24.start()) + " " + s.substring(m24.end()));
                }
            } else {
                Matcher mk = KN_TIME.matcher(s);
                if (mk.find()) {
                    int h = Integer.parseInt(mk.group(1));
                    int min = mk.group(2) == null ? 0 : Integer.parseInt(mk.group(2));
                    if (h >= 1 && h <= 12 && min < 60) {
                        boolean pm;
                        if (s.contains("ಬೆಳಿಗ್ಗೆ") || s.contains("ಬೆಳಗ್ಗೆ")) pm = false;
                        else if (s.contains("ಮಧ್ಯಾಹ್ನ") || s.contains("ಸಂಜೆ") || s.contains("ರಾತ್ರಿ")) pm = h != 12;
                        else pm = h <= 7; // "5 ಗಂಟೆ" usually means 5 PM
                        hour = (h % 12) + (pm ? 12 : 0);
                        if (h == 12 && !s.contains("ರಾತ್ರಿ")) hour = 12;
                        minute = min;
                    }
                }
            }
        }
        for (String w : new String[]{"this morning", "this evening", "in the morning",
                "in the evening", "morning", "evening"}) {
            s = strip(s, w);
        }
        if (hour < 0) {
            if (has(lower, "morning") || s.contains("ಬೆಳಿಗ್ಗೆ") || s.contains("ಬೆಳಗ್ಗೆ")) hour = 9;
            else if (has(lower, "evening") || s.contains("ಸಂಜೆ")) hour = 18;
            else if (s.contains("ರಾತ್ರಿ")) hour = 20;
        }

        // ----- Urgency -----
        if (has(lower, "urgent") || has(lower, "urgently") || has(lower, "asap")
                || has(lower, "high priority") || has(lower, "important")
                || s.contains("ತುರ್ತು") || s.contains("ಅರ್ಜೆಂಟ್") || s.contains("ಮುಖ್ಯ")) {
            r.urgency = Task.URGENCY_HIGH;
        } else if (has(lower, "low priority") || has(lower, "whenever") || has(lower, "no rush")) {
            r.urgency = Task.URGENCY_LOW;
        }
        for (String w : new String[]{"it's urgent", "its urgent", "it is urgent", "urgently",
                "urgent", "asap", "high priority", "low priority", "no rush"}) {
            s = strip(s, w);
        }

        // ----- Combine -----
        if (hour >= 0) {
            if (day == null) {
                day = addDays(now, 0);
                Calendar test = (Calendar) day.clone();
                test.set(Calendar.HOUR_OF_DAY, hour);
                test.set(Calendar.MINUTE, minute);
                if (test.before(now)) day = addDays(now, 1); // time already passed today
            }
            day.set(Calendar.HOUR_OF_DAY, hour);
            day.set(Calendar.MINUTE, minute);
            r.hasTime = true;
        }
        if (day != null) r.due = day.getTimeInMillis();

        r.title = tidy(s);
        if (r.title.isEmpty()) r.title = input == null ? "" : input.trim();
        return r;
    }

    private static Calendar addDays(Calendar now, int days) {
        Calendar c = (Calendar) now.clone();
        c.add(Calendar.DAY_OF_YEAR, days);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    private static boolean has(String lower, String word) {
        return Pattern.compile("\\b" + Pattern.quote(word) + "\\b").matcher(lower).find();
    }

    /** Removes an English phrase (case-insensitive, whole words). */
    private static String strip(String s, String phrase) {
        return s.replaceAll("(?i)\\b" + Pattern.quote(phrase) + "\\b", " ");
    }

    private static String tidy(String s) {
        String t = s.replaceAll("\\s+", " ").trim();
        // drop dangling joiners left at the end, e.g. "Pay bill by"
        t = t.replaceAll("(?i)[\\s,]+(by|at|on|for|and|before|it's|is)$", "");
        t = t.replaceAll("(?i)^(by|at|on|and)\\s+", "");
        t = t.replaceAll("\\s+([,.!?])", "$1").replaceAll("^[,.:;\\-\\s]+|[,:;\\-\\s]+$", "");
        if (!t.isEmpty()) t = Character.toUpperCase(t.charAt(0)) + t.substring(1);
        return t;
    }

    /** Kannada digits ೦-೯ to 0-9. */
    private static String normaliseDigits(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) {
            if (ch >= '೦' && ch <= '೯') b.append((char) ('0' + (ch - '೦')));
            else b.append(ch);
        }
        return b.toString();
    }
}
