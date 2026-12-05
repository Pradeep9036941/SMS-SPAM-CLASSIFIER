package com.spamdetector.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Persists scan history and sender allowlist/blocklist locally in SharedPreferences.
 */
public class AndroidRuleAndHistoryStore {

    private static final String PREFS_NAME = "spam_detector_data";
    private static final String KEY_ALLOWLIST = "allowlist_json";
    private static final String KEY_BLOCKLIST = "blocklist_json";
    private static final String KEY_HISTORY = "history_json";
    private static final int MAX_HISTORY = 20;

    public static final class HistoryEntry {
        public final String message;
        public final String sender;
        public final String label;
        public final String category;
        public final String confidence;
        public final boolean isSpam;

        public HistoryEntry(
            String message,
            String sender,
            String label,
            String category,
            String confidence,
            boolean isSpam
        ) {
            this.message = message;
            this.sender = sender;
            this.label = label;
            this.category = category;
            this.confidence = confidence;
            this.isSpam = isSpam;
        }
    }

    private final SharedPreferences prefs;

    public AndroidRuleAndHistoryStore(Context context) {
        this.prefs = context.getApplicationContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public List<String> getAllowlist() {
        return readStringList(KEY_ALLOWLIST);
    }

    public List<String> getBlocklist() {
        return readStringList(KEY_BLOCKLIST);
    }

    public void addRule(boolean isBlock, String value) {
        String cleaned = value == null ? "" : value.trim();
        if (cleaned.isEmpty()) return;

        Set<String> allow = new LinkedHashSet<>(getAllowlist());
        Set<String> block = new LinkedHashSet<>(getBlocklist());

        if (isBlock) {
            allow.removeIf(s -> s.equalsIgnoreCase(cleaned));
            block.add(cleaned);
        } else {
            block.removeIf(s -> s.equalsIgnoreCase(cleaned));
            allow.add(cleaned);
        }

        writeStringList(KEY_ALLOWLIST, new ArrayList<>(allow));
        writeStringList(KEY_BLOCKLIST, new ArrayList<>(block));
    }

    public void removeRule(boolean isBlock, String value) {
        String cleaned = value == null ? "" : value.trim();
        if (isBlock) {
            List<String> block = new ArrayList<>(getBlocklist());
            block.removeIf(s -> s.equalsIgnoreCase(cleaned));
            writeStringList(KEY_BLOCKLIST, block);
        } else {
            List<String> allow = new ArrayList<>(getAllowlist());
            allow.removeIf(s -> s.equalsIgnoreCase(cleaned));
            writeStringList(KEY_ALLOWLIST, allow);
        }
    }

    public String matchRule(String sender, String message) {
        String senderLower = sender == null ? "" : sender.trim().toLowerCase(Locale.ROOT);
        String msgLower = message == null ? "" : message.toLowerCase(Locale.ROOT);

        for (String blocked : getBlocklist()) {
            String token = blocked.toLowerCase(Locale.ROOT);
            if ((!senderLower.isEmpty() && senderLower.contains(token)) || msgLower.contains(token)) {
                return "BLOCK:" + blocked;
            }
        }
        for (String allowed : getAllowlist()) {
            String token = allowed.toLowerCase(Locale.ROOT);
            if (!senderLower.isEmpty() && senderLower.contains(token)) {
                return "ALLOW:" + allowed;
            }
        }
        return null;
    }

    public void addHistory(OfflineSpamEngine.PredictionResult result, String sender) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
            JSONArray updated = new JSONArray();

            JSONObject obj = new JSONObject();
            obj.put("message", result.message);
            obj.put("sender", sender == null ? "" : sender.trim());
            obj.put("label", result.label);
            obj.put("category", result.category);
            obj.put("confidence", result.formattedConfidence());
            obj.put("is_spam", result.isSpam);
            updated.put(obj);

            for (int i = 0; i < arr.length() && updated.length() < MAX_HISTORY; i++) {
                updated.put(arr.get(i));
            }
            prefs.edit().putString(KEY_HISTORY, updated.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public List<HistoryEntry> getHistory() {
        List<HistoryEntry> entries = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null) {
                    entries.add(new HistoryEntry(
                        obj.optString("message", ""),
                        obj.optString("sender", ""),
                        obj.optString("label", "Not Spam"),
                        obj.optString("category", ""),
                        obj.optString("confidence", ""),
                        obj.optBoolean("is_spam", false)
                    ));
                }
            }
        } catch (Exception ignored) {
        }
        return entries;
    }

    public void clearHistory() {
        prefs.edit().putString(KEY_HISTORY, "[]").apply();
    }

    private List<String> readStringList(String key) {
        List<String> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(key, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String val = arr.optString(i, "").trim();
                if (!val.isEmpty()) list.add(val);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private void writeStringList(String key, List<String> items) {
        JSONArray arr = new JSONArray();
        for (String item : items) {
            arr.put(item);
        }
        prefs.edit().putString(key, arr.toString()).apply();
    }
}
