package com.spamdetector.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Converts text messages into L2-normalized sublinear TF-IDF sparse vectors.
 */
public class TfidfVectorizer implements Serializable {

    private static final long serialVersionUID = 1L;

    private final TextTokenizer tokenizer;
    private final int minDf;
    private final boolean sublinearTf;

    private final Map<String, Integer> vocabulary = new LinkedHashMap<>();
    private final List<String> featureNames = new ArrayList<>();
    private double[] idfWeights = new double[0];

    public TfidfVectorizer(TextTokenizer tokenizer, int minDf, boolean sublinearTf) {
        this.tokenizer = tokenizer;
        this.minDf = Math.max(1, minDf);
        this.sublinearTf = sublinearTf;
    }

    public List<Map<Integer, Double>> fitTransform(List<String> documents) {
        fit(documents);
        return transformAll(documents);
    }

    public void fit(List<String> documents) {
        vocabulary.clear();
        featureNames.clear();

        Map<String, Integer> docFreq = new LinkedHashMap<>();
        for (String doc : documents) {
            Set<String> seenInDoc = new HashSet<>(tokenizer.tokenize(doc));
            for (String token : seenInDoc) {
                docFreq.merge(token, 1, Integer::sum);
            }
        }

        List<Double> idfList = new ArrayList<>();
        int totalDocs = documents.size();
        for (Map.Entry<String, Integer> entry : docFreq.entrySet()) {
            int df = entry.getValue();
            if (df >= minDf) {
                int idx = featureNames.size();
                vocabulary.put(entry.getKey(), idx);
                featureNames.add(entry.getKey());
                double idf = Math.log((1.0 + totalDocs) / (1.0 + df)) + 1.0;
                idfList.add(idf);
            }
        }

        idfWeights = new double[idfList.size()];
        for (int i = 0; i < idfList.size(); i++) {
            idfWeights[i] = idfList.get(i);
        }
    }

    public List<Map<Integer, Double>> transformAll(List<String> documents) {
        List<Map<Integer, Double>> vectors = new ArrayList<>(documents.size());
        for (String doc : documents) {
            vectors.add(transform(doc));
        }
        return vectors;
    }

    public Map<Integer, Double> transform(String document) {
        Map<Integer, Integer> counts = new HashMap<>();
        for (String token : tokenizer.tokenize(document)) {
            Integer idx = vocabulary.get(token);
            if (idx != null) {
                counts.merge(idx, 1, Integer::sum);
            }
        }

        Map<Integer, Double> weights = new HashMap<>(counts.size());
        double normSquared = 0.0;
        for (Map.Entry<Integer, Integer> entry : counts.entrySet()) {
            int idx = entry.getKey();
            int rawTf = entry.getValue();
            double tf = sublinearTf ? (1.0 + Math.log(rawTf)) : rawTf;
            double tfidf = tf * idfWeights[idx];
            weights.put(idx, tfidf);
            normSquared += tfidf * tfidf;
        }

        if (normSquared > 0.0) {
            double norm = Math.sqrt(normSquared);
            for (Map.Entry<Integer, Double> entry : weights.entrySet()) {
                entry.setValue(entry.getValue() / norm);
            }
        }
        return weights;
    }

    public int getVocabularySize() {
        return featureNames.size();
    }

    public String getFeatureName(int index) {
        return featureNames.get(index);
    }
}
