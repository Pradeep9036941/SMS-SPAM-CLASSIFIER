package com.spamdetector.model;

import java.io.Serializable;

/**
 * Serializable container holding the trained vectorizer, classifier, and model name.
 */
public class TrainedModelBundle implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String modelName;
    private final TfidfVectorizer vectorizer;
    private final NaiveBayesClassifier classifier;

    public TrainedModelBundle(
        String modelName,
        TfidfVectorizer vectorizer,
        NaiveBayesClassifier classifier
    ) {
        this.modelName = modelName;
        this.vectorizer = vectorizer;
        this.classifier = classifier;
    }

    public String getModelName() {
        return modelName;
    }

    public TfidfVectorizer getVectorizer() {
        return vectorizer;
    }

    public NaiveBayesClassifier getClassifier() {
        return classifier;
    }
}
