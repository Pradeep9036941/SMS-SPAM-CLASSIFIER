package com.spamdetector.cli;

import com.spamdetector.model.DatasetLoader;
import com.spamdetector.model.DatasetLoader.DatasetSplit;
import com.spamdetector.model.DatasetLoader.LabeledMessage;
import com.spamdetector.model.NaiveBayesClassifier;
import com.spamdetector.model.NaiveBayesClassifier.Variant;
import com.spamdetector.model.TextTokenizer;
import com.spamdetector.model.TfidfVectorizer;
import com.spamdetector.model.TrainedModelBundle;
import com.spamdetector.util.JsonUtil;

import java.io.IOException;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * End-to-end Java ML training pipeline for the AI Spam Detection System.
 */
public final class TrainModel {

    private record CandidateResult(
        String name,
        NaiveBayesClassifier model,
        double accuracy,
        double precision,
        double recall,
        double f1Score,
        int tn,
        int fp,
        int fn,
        int tp
    ) {
    }

    private TrainModel() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== Java AI Spam Detection System: Training Pipeline ===");
        Path dataDir = Path.of("data");
        Path modelDir = Path.of("models");
        Path dataFile = DatasetLoader.downloadAndExtract(dataDir);
        trainAndSave(dataFile, dataDir.resolve("user_feedback.tsv"), modelDir);
        System.out.println("Training pipeline completed successfully.");
    }

    public static Map<String, Object> trainAndSave(Path dataFile, Path modelDir) throws IOException {
        return trainAndSave(dataFile, null, modelDir);
    }

    public static Map<String, Object> trainAndSave(
        Path dataFile,
        Path feedbackFile,
        Path modelDir
    ) throws IOException {
        List<LabeledMessage> baseRecords = DatasetLoader.load(dataFile);
        List<LabeledMessage> feedbackRecords = (feedbackFile != null && Files.exists(feedbackFile))
            ? DatasetLoader.load(feedbackFile)
            : List.of();
        DatasetSplit split = DatasetLoader.stratifiedSplit(baseRecords, 0.2, 42L);

        List<String> trainMessages = new ArrayList<>(split.trainMessages());
        List<Integer> trainLabels = new ArrayList<>(split.trainLabels());
        for (int repeat = 0; repeat < 3; repeat++) {
            for (LabeledMessage fb : feedbackRecords) {
                trainMessages.add(fb.message());
                trainLabels.add(fb.label());
            }
        }

        System.out.println("\nVectorizing messages with TF-IDF (unigrams + bigrams + structural signals)...");
        int minDf = baseRecords.size() < 100 ? 1 : 2;
        TfidfVectorizer vectorizer = new TfidfVectorizer(new TextTokenizer(true), minDf, true);
        List<Map<Integer, Double>> xTrain = vectorizer.fitTransform(trainMessages);
        List<Map<Integer, Double>> xTest = vectorizer.transformAll(split.testMessages());

        List<Map.Entry<String, NaiveBayesClassifier>> candidates = List.of(
            Map.entry("Multinomial Naive Bayes (alpha=0.1)", new NaiveBayesClassifier(Variant.MULTINOMIAL, 0.1)),
            Map.entry("Multinomial Naive Bayes (alpha=0.5)", new NaiveBayesClassifier(Variant.MULTINOMIAL, 0.5)),
            Map.entry("Multinomial Naive Bayes (alpha=1.0)", new NaiveBayesClassifier(Variant.MULTINOMIAL, 1.0)),
            Map.entry("Complement Naive Bayes (alpha=0.5)", new NaiveBayesClassifier(Variant.COMPLEMENT, 0.5))
        );

        List<CandidateResult> results = new ArrayList<>();
        for (Map.Entry<String, NaiveBayesClassifier> entry : candidates) {
            System.out.println("Training " + entry.getKey() + "...");
            CandidateResult res = evaluateCandidate(
                entry.getKey(),
                entry.getValue(),
                xTrain,
                trainLabels,
                xTest,
                split.testLabels(),
                vectorizer.getVocabularySize()
            );
            results.add(res);
            System.out.printf(
                Locale.US,
                "  -> Accuracy: %.2f%% | Precision: %.2f%% | Recall: %.2f%% | F1: %.2f%% | FP: %d%n",
                res.accuracy(), res.precision(), res.recall(), res.f1Score(), res.fp()
            );
        }

        CandidateResult best = results.stream()
            .max(Comparator
                .comparingDouble(CandidateResult::f1Score)
                .thenComparingInt(r -> -r.fp())
                .thenComparingDouble(CandidateResult::accuracy))
            .orElseThrow();

        System.out.println("\nSelected Best Model: " + best.name());
        System.out.printf(
            "Confusion Matrix -> TN: %d, FP: %d, FN: %d, TP: %d%n",
            best.tn(), best.fp(), best.fn(), best.tp()
        );

        Files.createDirectories(modelDir);
        Path modelPath = modelDir.resolve("spam_classifier.ser");
        Path metricsPath = modelDir.resolve("metrics.json");

        TrainedModelBundle bundle = new TrainedModelBundle(best.name(), vectorizer, best.model());
        try (ObjectOutputStream oos = new ObjectOutputStream(Files.newOutputStream(modelPath))) {
            oos.writeObject(bundle);
        }

        Map<String, Object> metricsPayload = buildMetricsPayload(best, results, split, vectorizer);
        Files.writeString(metricsPath, JsonUtil.stringifyPretty(metricsPayload), StandardCharsets.UTF_8);

        System.out.println("Saved serialized model to " + modelPath);
        System.out.println("Saved evaluation metrics to " + metricsPath);
        return metricsPayload;
    }

    private static CandidateResult evaluateCandidate(
        String name,
        NaiveBayesClassifier model,
        List<Map<Integer, Double>> xTrain,
        List<Integer> yTrain,
        List<Map<Integer, Double>> xTest,
        List<Integer> yTest,
        int vocabSize
    ) {
        model.fit(xTrain, yTrain, vocabSize);
        int tn = 0, fp = 0, fn = 0, tp = 0;

        for (int i = 0; i < xTest.size(); i++) {
            int actual = yTest.get(i);
            int predicted = model.predict(xTest.get(i));
            if (actual == 1 && predicted == 1) tp++;
            else if (actual == 0 && predicted == 1) fp++;
            else if (actual == 1 && predicted == 0) fn++;
            else tn++;
        }

        double accuracy = round2((double) (tp + tn) / xTest.size() * 100.0);
        double precision = (tp + fp) == 0 ? 0.0 : round2((double) tp / (tp + fp) * 100.0);
        double recall = (tp + fn) == 0 ? 0.0 : round2((double) tp / (tp + fn) * 100.0);
        double f1 = (precision + recall) == 0.0 ? 0.0 : round2(2.0 * precision * recall / (precision + recall));

        return new CandidateResult(name, model, accuracy, precision, recall, f1, tn, fp, fn, tp);
    }

    private static Map<String, Object> buildMetricsPayload(
        CandidateResult best,
        List<CandidateResult> results,
        DatasetSplit split,
        TfidfVectorizer vectorizer
    ) {
        Map<String, Object> cm = new LinkedHashMap<>();
        cm.put("tn", best.tn());
        cm.put("fp", best.fp());
        cm.put("fn", best.fn());
        cm.put("tp", best.tp());

        Map<String, Object> dataset = new LinkedHashMap<>();
        dataset.put("source", "UCI SMS Spam Collection");
        dataset.put("total_messages", split.totalMessages());
        dataset.put("spam_messages", split.spamMessages());
        dataset.put("ham_messages", split.hamMessages());
        dataset.put("train_size", split.trainMessages().size());
        dataset.put("test_size", split.testMessages().size());
        dataset.put("vocabulary_size", vectorizer.getVocabularySize());

        List<Map<String, Object>> candidateList = new ArrayList<>();
        for (CandidateResult r : results) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("name", r.name());
            c.put("accuracy", r.accuracy());
            c.put("precision", r.precision());
            c.put("recall", r.recall());
            c.put("f1_score", r.f1Score());
            c.put("false_positives", r.fp());
            c.put("false_negatives", r.fn());
            candidateList.add(c);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("trained_at", Instant.now().toString());
        payload.put("selected_model", best.name());
        payload.put("accuracy", best.accuracy());
        payload.put("precision", best.precision());
        payload.put("recall", best.recall());
        payload.put("f1_score", best.f1Score());
        payload.put("confusion_matrix", cm);
        payload.put("dataset", dataset);
        payload.put("candidates", candidateList);
        payload.put("top_keywords", extractTopKeywords(best.model(), vectorizer, 12));
        return payload;
    }

    private static Map<String, List<String>> extractTopKeywords(
        NaiveBayesClassifier model,
        TfidfVectorizer vectorizer,
        int topN
    ) {
        double[] weights = model.getSpamFeatureWeights();
        List<Integer> indices = new ArrayList<>(weights.length);
        for (int i = 0; i < weights.length; i++) {
            indices.add(i);
        }
        indices.sort(Comparator.comparingDouble((Integer idx) -> weights[idx]).reversed());

        int limit = Math.min(topN, indices.size());
        List<String> spamTerms = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            spamTerms.add(vectorizer.getFeatureName(indices.get(i)));
        }

        List<String> hamTerms = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            hamTerms.add(vectorizer.getFeatureName(indices.get(indices.size() - 1 - i)));
        }

        Map<String, List<String>> keywords = new LinkedHashMap<>();
        keywords.put("spam", spamTerms);
        keywords.put("ham", hamTerms);
        return keywords;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
