package com.spamdetector.model;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java Multinomial and Complement Naive Bayes classifier for TF-IDF text vectors.
 */
public class NaiveBayesClassifier implements Serializable {

    private static final long serialVersionUID = 1L;

    public enum Variant {
        MULTINOMIAL,
        COMPLEMENT
    }

    private final Variant variant;
    private final double alpha;

    private int vocabSize;
    private double[] classLogPrior;
    private double[][] featureLogProb;
    private double[] spamFeatureWeights;

    public NaiveBayesClassifier(Variant variant, double alpha) {
        this.variant = variant;
        this.alpha = alpha;
    }

    public void fit(List<Map<Integer, Double>> vectors, List<Integer> labels, int vocabSize) {
        this.vocabSize = vocabSize;
        this.classLogPrior = new double[2];
        this.featureLogProb = new double[2][vocabSize];
        this.spamFeatureWeights = new double[vocabSize];

        double[] classDocCounts = new double[2];
        double[][] featureSums = new double[2][vocabSize];
        double[] classFeatureTotals = new double[2];

        for (int i = 0; i < vectors.size(); i++) {
            int label = labels.get(i);
            classDocCounts[label] += 1.0;
            for (Map.Entry<Integer, Double> entry : vectors.get(i).entrySet()) {
                int idx = entry.getKey();
                double val = entry.getValue();
                featureSums[label][idx] += val;
                classFeatureTotals[label] += val;
            }
        }

        double totalDocs = vectors.size();
        classLogPrior[0] = Math.log(classDocCounts[0] / totalDocs);
        classLogPrior[1] = Math.log(classDocCounts[1] / totalDocs);

        if (variant == Variant.MULTINOMIAL) {
            for (int c = 0; c < 2; c++) {
                double denom = Math.log(classFeatureTotals[c] + alpha * vocabSize);
                for (int j = 0; j < vocabSize; j++) {
                    featureLogProb[c][j] = Math.log(featureSums[c][j] + alpha) - denom;
                }
            }
        } else {
            // Complement Naive Bayes: estimate weights from complement class, then normalize.
            for (int c = 0; c < 2; c++) {
                int other = 1 - c;
                double denom = classFeatureTotals[other] + alpha * vocabSize;
                double[] rawWeights = new double[vocabSize];
                double sumAbs = 0.0;
                for (int j = 0; j < vocabSize; j++) {
                    double w = -Math.log((featureSums[other][j] + alpha) / denom);
                    rawWeights[j] = w;
                    sumAbs += Math.abs(w);
                }
                for (int j = 0; j < vocabSize; j++) {
                    featureLogProb[c][j] = sumAbs > 0.0 ? rawWeights[j] / sumAbs : 0.0;
                }
            }
        }

        for (int j = 0; j < vocabSize; j++) {
            spamFeatureWeights[j] = featureLogProb[1][j] - featureLogProb[0][j];
        }
    }

    public double[] predictProba(Map<Integer, Double> vector) {
        double[] logScores = new double[2];
        for (int c = 0; c < 2; c++) {
            double score = variant == Variant.MULTINOMIAL ? classLogPrior[c] : 0.0;
            for (Map.Entry<Integer, Double> entry : vector.entrySet()) {
                int idx = entry.getKey();
                if (idx >= 0 && idx < vocabSize) {
                    score += entry.getValue() * featureLogProb[c][idx];
                }
            }
            logScores[c] = score;
        }

        if (variant == Variant.COMPLEMENT) {
            // Scale complement scores for calibrated probability output.
            logScores[0] *= 15.0;
            logScores[1] *= 15.0;
        }

        double maxScore = Math.max(logScores[0], logScores[1]);
        double expHam = Math.exp(logScores[0] - maxScore);
        double expSpam = Math.exp(logScores[1] - maxScore);
        double sum = expHam + expSpam;
        return new double[]{expHam / sum, expSpam / sum};
    }

    public int predict(Map<Integer, Double> vector) {
        double[] probs = predictProba(vector);
        return probs[1] >= probs[0] ? 1 : 0;
    }

    public double[] getSpamFeatureWeights() {
        return spamFeatureWeights;
    }
}
