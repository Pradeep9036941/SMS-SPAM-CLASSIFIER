package com.spamdetector.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Downloads, parses, and splits the UCI SMS Spam Collection dataset.
 */
public final class DatasetLoader {

    public static final String DATASET_URL =
        "https://archive.ics.uci.edu/ml/machine-learning-databases/00228/smsspamcollection.zip";

    public record LabeledMessage(String message, int label) {
    }

    public record DatasetSplit(
        List<String> trainMessages,
        List<Integer> trainLabels,
        List<String> testMessages,
        List<Integer> testLabels,
        int totalMessages,
        int spamMessages,
        int hamMessages
    ) {
    }

    private DatasetLoader() {
    }

    public static Path downloadAndExtract(Path dataDir) throws IOException, InterruptedException {
        Files.createDirectories(dataDir);
        Path zipPath = dataDir.resolve("smsspamcollection.zip");
        Path dataFile = dataDir.resolve("SMSSpamCollection");

        if (Files.exists(dataFile)) {
            System.out.println("Dataset already cached locally: " + dataFile);
            return dataFile;
        }

        System.out.println("Downloading UCI SMS Spam Collection dataset...");
        HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(DATASET_URL))
            .timeout(Duration.ofSeconds(40))
            .GET()
            .build();

        HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new IOException("Failed to download dataset. HTTP status: " + response.statusCode());
        }
        Files.write(zipPath, response.body());

        System.out.println("Extracting dataset...");
        try (InputStream fis = Files.newInputStream(zipPath);
             ZipInputStream zis = new ZipInputStream(fis)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                Path target = dataDir.resolve(entry.getName()).normalize();
                if (!target.startsWith(dataDir.normalize())) {
                    throw new IOException("Blocked suspicious zip entry: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    if (target.getParent() != null) {
                        Files.createDirectories(target.getParent());
                    }
                    Files.write(target, zis.readAllBytes());
                }
                zis.closeEntry();
            }
        }
        System.out.println("Dataset ready.");
        return dataFile;
    }

    public static List<LabeledMessage> load(Path dataFile) throws IOException {
        List<LabeledMessage> records = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(dataFile, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                int tabIdx = line.indexOf('\t');
                if (tabIdx <= 0) {
                    continue;
                }
                String rawLabel = line.substring(0, tabIdx).trim();
                String message = line.substring(tabIdx + 1).trim();
                if (message.isEmpty()) {
                    continue;
                }
                if ("spam".equalsIgnoreCase(rawLabel)) {
                    records.add(new LabeledMessage(message, 1));
                } else if ("ham".equalsIgnoreCase(rawLabel)) {
                    records.add(new LabeledMessage(message, 0));
                }
            }
        }
        return records;
    }

    public static List<LabeledMessage> loadWithFeedback(Path dataFile, Path feedbackFile) throws IOException {
        List<LabeledMessage> combined = new ArrayList<>(load(dataFile));
        if (feedbackFile != null && Files.exists(feedbackFile)) {
            List<LabeledMessage> feedback = load(feedbackFile);
            // Weight user-corrected feedback slightly higher so new patterns take effect cleanly.
            for (int i = 0; i < 3; i++) {
                combined.addAll(feedback);
            }
        }
        return combined;
    }

    public static DatasetSplit stratifiedSplit(List<LabeledMessage> records, double testRatio, long seed) {
        List<LabeledMessage> ham = new ArrayList<>();
        List<LabeledMessage> spam = new ArrayList<>();
        for (LabeledMessage rec : records) {
            if (rec.label() == 1) {
                spam.add(rec);
            } else {
                ham.add(rec);
            }
        }

        Random random = new Random(seed);
        Collections.shuffle(ham, random);
        Collections.shuffle(spam, random);

        int hamTestCount = Math.max(1, (int) Math.round(ham.size() * testRatio));
        int spamTestCount = Math.max(1, (int) Math.round(spam.size() * testRatio));

        List<LabeledMessage> train = new ArrayList<>();
        List<LabeledMessage> test = new ArrayList<>();

        test.addAll(ham.subList(0, hamTestCount));
        train.addAll(ham.subList(hamTestCount, ham.size()));

        test.addAll(spam.subList(0, spamTestCount));
        train.addAll(spam.subList(spamTestCount, spam.size()));

        Collections.shuffle(train, random);
        Collections.shuffle(test, random);

        List<String> trainMessages = new ArrayList<>(train.size());
        List<Integer> trainLabels = new ArrayList<>(train.size());
        for (LabeledMessage item : train) {
            trainMessages.add(item.message());
            trainLabels.add(item.label());
        }

        List<String> testMessages = new ArrayList<>(test.size());
        List<Integer> testLabels = new ArrayList<>(test.size());
        for (LabeledMessage item : test) {
            testMessages.add(item.message());
            testLabels.add(item.label());
        }

        return new DatasetSplit(
            trainMessages,
            trainLabels,
            testMessages,
            testLabels,
            records.size(),
            spam.size(),
            ham.size()
        );
    }
}
