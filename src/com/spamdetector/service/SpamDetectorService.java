package com.spamdetector.service;

import com.spamdetector.cli.TrainModel;
import com.spamdetector.model.DatasetLoader;
import com.spamdetector.model.NaiveBayesClassifier;
import com.spamdetector.model.SpamCategoryClassifier;
import com.spamdetector.model.TfidfVectorizer;
import com.spamdetector.model.TrainedModelBundle;
import com.spamdetector.model.UrlPhishingAnalyzer;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Loads serialized NLP artifacts and provides single, batch, URL-aware, and rule-aware classification.
 */
public class SpamDetectorService {

    private final Path modelDir;
    private final Path modelFile;
    private final Path metricsFile;

    private TrainedModelBundle bundle;
    private String metricsJson;

    public SpamDetectorService(Path modelDir) {
        this.modelDir = modelDir;
        this.modelFile = modelDir.resolve("spam_classifier.ser");
        this.metricsFile = modelDir.resolve("metrics.json");
        load();
    }

    public final synchronized boolean load() {
        if (Files.exists(modelFile)) {
            try (ObjectInputStream ois = new ObjectInputStream(Files.newInputStream(modelFile))) {
                Object obj = ois.readObject();
                if (obj instanceof TrainedModelBundle loaded) {
                    this.bundle = loaded;
                }
            } catch (IOException | ClassNotFoundException e) {
                this.bundle = null;
            }
        } else {
            this.bundle = null;
        }

        if (Files.exists(metricsFile)) {
            try {
                this.metricsJson = Files.readString(metricsFile, StandardCharsets.UTF_8);
            } catch (IOException e) {
                this.metricsJson = null;
            }
        } else {
            this.metricsJson = null;
        }

        return isReady();
    }

    public synchronized Map<String, Object> retrain(Path dataDir) throws IOException, InterruptedException {
        Path dataFile = DatasetLoader.downloadAndExtract(dataDir);
        Path feedbackFile = dataDir.resolve("user_feedback.tsv");
        Map<String, Object> metrics = TrainModel.trainAndSave(dataFile, feedbackFile, modelDir);
        load();
        return metrics;
    }

    public boolean isReady() {
        return bundle != null;
    }

    public String getMetricsJson() {
        return metricsJson;
    }

    public Map<String, Object> predict(String message) {
        return predict(message, "", null);
    }

    public Map<String, Object> predict(String message, String sender, RuleAndHistoryStore ruleStore) {
        if (!isReady()) {
            throw new IllegalStateException("Model artifacts are not loaded. Run TrainModel first.");
        }
        String cleaned = message == null ? "" : message.trim();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("Message cannot be empty.");
        }

        TfidfVectorizer vectorizer = bundle.getVectorizer();
        NaiveBayesClassifier classifier = bundle.getClassifier();

        Map<Integer, Double> vector = vectorizer.transform(cleaned);
        double[] probs = classifier.predictProba(vector);
        double hamProb = probs[0] * 100.0;
        double spamProb = probs[1] * 100.0;

        UrlPhishingAnalyzer.UrlReport urlReport = UrlPhishingAnalyzer.analyze(cleaned);
        if (urlReport.riskScore() >= 45 && spamProb < 80.0) {
            // Boost spam probability when newly typed messages contain strong phishing link indicators.
            spamProb = Math.min(98.5, Math.max(spamProb, 50.0 + urlReport.riskScore() * 0.45));
            hamProb = Math.max(0.0, 100.0 - spamProb);
        }

        String ruleOverride = null;
        if (ruleStore != null) {
            String matched = ruleStore.matchRule(sender, cleaned);
            if (matched != null && matched.startsWith("BLOCK:")) {
                spamProb = 99.0;
                hamProb = 1.0;
                ruleOverride = "Blocked rule: " + matched.substring(6);
            } else if (matched != null && matched.startsWith("ALLOW:")) {
                spamProb = 1.0;
                hamProb = 99.0;
                ruleOverride = "Trusted sender: " + matched.substring(6);
            }
        }

        boolean isSpam = spamProb >= hamProb;
        double confidence = isSpam ? spamProb : hamProb;
        String category = SpamCategoryClassifier.categorize(cleaned, isSpam, urlReport);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", cleaned);
        result.put("sender", sender == null ? "" : sender.trim());
        result.put("prediction", isSpam ? "Spam" : "Not Spam");
        result.put("is_spam", isSpam);
        result.put("category", category);
        result.put("confidence", String.format(Locale.US, "%.2f%%", confidence));
        result.put("confidence_value", round2(confidence));
        result.put("spam_probability", round2(spamProb));
        result.put("ham_probability", round2(hamProb));
        result.put("risk_level", classifyRisk(spamProb));
        result.put("urls", urlReport.urls());
        result.put("url_findings", urlReport.findings());
        result.put("url_risk_score", urlReport.riskScore());
        result.put("has_suspicious_url", urlReport.hasSuspiciousUrl());
        if (ruleOverride != null) {
            result.put("rule_override", ruleOverride);
        }
        result.put("top_signals", explainMessage(vector, vectorizer, classifier, 6));
        return result;
    }

    public Map<String, Object> predictBatch(List<String> messages) {
        return predictBatch(messages, null);
    }

    public Map<String, Object> predictBatch(List<String> messages, RuleAndHistoryStore ruleStore) {
        List<Map<String, Object>> results = new ArrayList<>();
        for (String raw : messages) {
            if (raw != null && !raw.trim().isEmpty()) {
                results.add(predict(raw, "", ruleStore));
            }
        }
        if (results.isEmpty()) {
            throw new IllegalArgumentException("No valid non-empty messages provided.");
        }

        int spamCount = 0;
        for (Map<String, Object> item : results) {
            if (Boolean.TRUE.equals(item.get("is_spam"))) {
                spamCount++;
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", results.size());
        summary.put("spam_count", spamCount);
        summary.put("ham_count", results.size() - spamCount);
        summary.put("results", results);
        return summary;
    }

    private List<Map<String, Object>> explainMessage(
        Map<Integer, Double> vector,
        TfidfVectorizer vectorizer,
        NaiveBayesClassifier classifier,
        int maxTerms
    ) {
        double[] weights = classifier.getSpamFeatureWeights();
        List<Map<String, Object>> signals = new ArrayList<>();

        for (Map.Entry<Integer, Double> entry : vector.entrySet()) {
            int idx = entry.getKey();
            double contribution = entry.getValue() * weights[idx];
            Map<String, Object> signal = new LinkedHashMap<>();
            signal.put("term", vectorizer.getFeatureName(idx));
            signal.put("impact", Math.round(Math.abs(contribution) * 10000.0) / 10000.0);
            signal.put("leans", contribution >= 0.0 ? "spam" : "ham");
            signals.add(signal);
        }

        signals.sort(Comparator.comparingDouble(
            (Map<String, Object> m) -> ((Number) m.get("impact")).doubleValue()
        ).reversed());

        return signals.size() > maxTerms ? signals.subList(0, maxTerms) : signals;
    }

    private static String classifyRisk(double spamProbability) {
        if (spamProbability >= 85.0) {
            return "High";
        }
        if (spamProbability >= 50.0) {
            return "Medium";
        }
        return "Low";
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
