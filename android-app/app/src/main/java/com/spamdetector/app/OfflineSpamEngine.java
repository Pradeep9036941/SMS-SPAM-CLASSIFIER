package com.spamdetector.app;

import android.content.Context;

import com.spamdetector.model.NaiveBayesClassifier;
import com.spamdetector.model.TfidfVectorizer;
import com.spamdetector.model.TrainedModelBundle;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java offline spam inference engine running inside the Android app.
 */
public class OfflineSpamEngine {

    public static final String MODEL_ASSET_NAME = "spam_classifier.ser";

    public static final class SignalToken {
        public final String term;
        public final double impact;
        public final boolean leansSpam;

        public SignalToken(String term, double impact, boolean leansSpam) {
            this.term = term;
            this.impact = impact;
            this.leansSpam = leansSpam;
        }
    }

    public static final class PredictionResult {
        public final String message;
        public final boolean isSpam;
        public final String label;
        public final double confidence;
        public final double spamProbability;
        public final double hamProbability;
        public final String riskLevel;
        public final List<SignalToken> topSignals;

        public PredictionResult(
            String message,
            boolean isSpam,
            double confidence,
            double spamProbability,
            double hamProbability,
            String riskLevel,
            List<SignalToken> topSignals
        ) {
            this.message = message;
            this.isSpam = isSpam;
            this.label = isSpam ? "Spam" : "Not Spam";
            this.confidence = confidence;
            this.spamProbability = spamProbability;
            this.hamProbability = hamProbability;
            this.riskLevel = riskLevel;
            this.topSignals = Collections.unmodifiableList(topSignals);
        }

        public String formattedConfidence() {
            return String.format(Locale.US, "%.2f%%", confidence);
        }
    }

    private final TrainedModelBundle bundle;

    private OfflineSpamEngine(TrainedModelBundle bundle) {
        this.bundle = bundle;
    }

    public static OfflineSpamEngine fromAssets(Context context) throws IOException, ClassNotFoundException {
        try (InputStream is = context.getAssets().open(MODEL_ASSET_NAME)) {
            return fromStream(is);
        }
    }

    public static OfflineSpamEngine fromStream(InputStream inputStream)
        throws IOException, ClassNotFoundException {
        try (ObjectInputStream ois = new ObjectInputStream(inputStream)) {
            Object loaded = ois.readObject();
            if (!(loaded instanceof TrainedModelBundle modelBundle)) {
                throw new IOException("Invalid serialized spam model bundle.");
            }
            return new OfflineSpamEngine(modelBundle);
        }
    }

    public String getModelName() {
        return bundle.getModelName();
    }

    public int getVocabularySize() {
        return bundle.getVectorizer().getVocabularySize();
    }

    public PredictionResult predict(String message) {
        String cleaned = message == null ? "" : message.trim();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("Message cannot be empty.");
        }

        TfidfVectorizer vectorizer = bundle.getVectorizer();
        NaiveBayesClassifier classifier = bundle.getClassifier();

        Map<Integer, Double> vector = vectorizer.transform(cleaned);
        double[] probs = classifier.predictProba(vector);
        double hamProb = round2(probs[0] * 100.0);
        double spamProb = round2(probs[1] * 100.0);
        boolean isSpam = spamProb >= hamProb;
        double confidence = isSpam ? spamProb : hamProb;
        String riskLevel = classifyRisk(spamProb);

        List<SignalToken> signals = extractSignals(vector, vectorizer, classifier, 6);
        return new PredictionResult(cleaned, isSpam, confidence, spamProb, hamProb, riskLevel, signals);
    }

    private static List<SignalToken> extractSignals(
        Map<Integer, Double> vector,
        TfidfVectorizer vectorizer,
        NaiveBayesClassifier classifier,
        int maxTerms
    ) {
        double[] weights = classifier.getSpamFeatureWeights();
        List<SignalToken> signals = new ArrayList<>();
        for (Map.Entry<Integer, Double> entry : vector.entrySet()) {
            int idx = entry.getKey();
            double contribution = entry.getValue() * weights[idx];
            signals.add(new SignalToken(
                vectorizer.getFeatureName(idx),
                Math.abs(contribution),
                contribution >= 0.0
            ));
        }
        signals.sort(Comparator.comparingDouble((SignalToken s) -> s.impact).reversed());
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
