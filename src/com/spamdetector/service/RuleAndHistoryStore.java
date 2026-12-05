package com.spamdetector.service;

import com.spamdetector.util.JsonUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Persists sender allowlist/blocklist rules and recent scan history on disk.
 */
public class RuleAndHistoryStore {

    private static final int MAX_HISTORY = 30;

    private final Path rulesFile;
    private final Path historyFile;

    private final Set<String> allowlist = new LinkedHashSet<>();
    private final Set<String> blocklist = new LinkedHashSet<>();
    private final List<Map<String, Object>> history = new ArrayList<>();

    public RuleAndHistoryStore(Path dataDir) {
        this.rulesFile = dataDir.resolve("rules.json");
        this.historyFile = dataDir.resolve("history.json");
        load();
    }

    @SuppressWarnings("unchecked")
    public final synchronized void load() {
        allowlist.clear();
        blocklist.clear();
        history.clear();

        if (Files.exists(rulesFile)) {
            try {
                Map<String, Object> map = JsonUtil.parseObject(
                    Files.readString(rulesFile, StandardCharsets.UTF_8)
                );
                if (map.get("allowlist") instanceof List<?> list) {
                    for (Object item : list) {
                        if (item != null && !item.toString().isBlank()) {
                            allowlist.add(item.toString().trim());
                        }
                    }
                }
                if (map.get("blocklist") instanceof List<?> list) {
                    for (Object item : list) {
                        if (item != null && !item.toString().isBlank()) {
                            blocklist.add(item.toString().trim());
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }

        if (Files.exists(historyFile)) {
            try {
                Object parsed = JsonUtil.parse(Files.readString(historyFile, StandardCharsets.UTF_8));
                if (parsed instanceof List<?> list) {
                    for (Object entry : list) {
                        if (entry instanceof Map<?, ?> map) {
                            history.add((Map<String, Object>) map);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    public synchronized Map<String, Object> getRules() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("allowlist", new ArrayList<>(allowlist));
        map.put("blocklist", new ArrayList<>(blocklist));
        return map;
    }

    public synchronized void addRule(String type, String value) throws IOException {
        String cleaned = value == null ? "" : value.trim();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("Rule value cannot be empty.");
        }
        if ("allow".equalsIgnoreCase(type)) {
            blocklist.removeIf(v -> v.equalsIgnoreCase(cleaned));
            allowlist.add(cleaned);
        } else if ("block".equalsIgnoreCase(type)) {
            allowlist.removeIf(v -> v.equalsIgnoreCase(cleaned));
            blocklist.add(cleaned);
        } else {
            throw new IllegalArgumentException("Rule type must be 'allow' or 'block'.");
        }
        saveRules();
    }

    public synchronized void removeRule(String type, String value) throws IOException {
        String cleaned = value == null ? "" : value.trim();
        if ("allow".equalsIgnoreCase(type)) {
            allowlist.removeIf(v -> v.equalsIgnoreCase(cleaned));
        } else if ("block".equalsIgnoreCase(type)) {
            blocklist.removeIf(v -> v.equalsIgnoreCase(cleaned));
        }
        saveRules();
    }

    public synchronized String matchRule(String sender, String message) {
        String senderLower = sender == null ? "" : sender.trim().toLowerCase(Locale.ROOT);
        String msgLower = message == null ? "" : message.toLowerCase(Locale.ROOT);

        for (String blocked : blocklist) {
            String token = blocked.toLowerCase(Locale.ROOT);
            if ((!senderLower.isEmpty() && senderLower.contains(token)) || msgLower.contains(token)) {
                return "BLOCK:" + blocked;
            }
        }
        for (String allowed : allowlist) {
            String token = allowed.toLowerCase(Locale.ROOT);
            if (!senderLower.isEmpty() && senderLower.contains(token)) {
                return "ALLOW:" + allowed;
            }
        }
        return null;
    }

    public synchronized List<Map<String, Object>> getHistory() {
        return new ArrayList<>(history);
    }

    public synchronized void recordHistory(Map<String, Object> prediction, String sender) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("timestamp", Instant.now().toString());
        item.put("sender", sender == null ? "" : sender.trim());
        item.put("message", prediction.get("message"));
        item.put("prediction", prediction.get("prediction"));
        item.put("is_spam", prediction.get("is_spam"));
        item.put("confidence", prediction.get("confidence"));
        item.put("category", prediction.get("category"));
        item.put("risk_level", prediction.get("risk_level"));

        history.add(0, item);
        while (history.size() > MAX_HISTORY) {
            history.remove(history.size() - 1);
        }
        try {
            saveHistory();
        } catch (IOException ignored) {
        }
    }

    public synchronized void clearHistory() throws IOException {
        history.clear();
        saveHistory();
    }

    private void saveRules() throws IOException {
        Files.createDirectories(rulesFile.getParent());
        Files.writeString(rulesFile, JsonUtil.stringifyPretty(getRules()), StandardCharsets.UTF_8);
    }

    private void saveHistory() throws IOException {
        Files.createDirectories(historyFile.getParent());
        Files.writeString(historyFile, JsonUtil.stringifyPretty(history), StandardCharsets.UTF_8);
    }
}
