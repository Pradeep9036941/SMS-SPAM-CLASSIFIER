package com.spamdetector.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/**
 * Persists user-corrected predictions for active retraining.
 */
public class FeedbackStore {

    private final Path feedbackFile;

    public FeedbackStore(Path dataDir) {
        this.feedbackFile = dataDir.resolve("user_feedback.tsv");
    }

    public Path getFeedbackFile() {
        return feedbackFile;
    }

    public synchronized void addFeedback(String message, boolean isSpam) throws IOException {
        if (message == null || message.trim().isEmpty()) {
            throw new IllegalArgumentException("Message cannot be empty.");
        }
        Files.createDirectories(feedbackFile.getParent());
        String sanitized = message.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ').trim();
        String label = isSpam ? "spam" : "ham";
        String line = label + "\t" + sanitized + System.lineSeparator();
        Files.writeString(
            feedbackFile,
            line,
            StandardCharsets.UTF_8,
            StandardOpenOption.CREATE,
            StandardOpenOption.APPEND
        );
    }

    public synchronized int count() throws IOException {
        if (!Files.exists(feedbackFile)) {
            return 0;
        }
        List<String> lines = Files.readAllLines(feedbackFile, StandardCharsets.UTF_8);
        int valid = 0;
        for (String line : lines) {
            if (!line.isBlank() && line.contains("\t")) {
                valid++;
            }
        }
        return valid;
    }
}
