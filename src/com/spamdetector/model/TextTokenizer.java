package com.spamdetector.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts normalized unigram and bigram tokens from SMS and email messages.
 */
public class TextTokenizer implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[a-z0-9]{2,}|[£$€!]");

    private static final Set<String> STOP_WORDS = Set.of(
        "a", "about", "above", "after", "again", "against", "all", "am", "an", "and",
        "any", "are", "as", "at", "be", "because", "been", "before", "being", "below",
        "between", "both", "but", "by", "can", "could", "did", "do", "does", "doing",
        "down", "during", "each", "few", "for", "from", "further", "had", "has", "have",
        "having", "he", "her", "here", "hers", "herself", "him", "himself", "his", "how",
        "if", "in", "into", "is", "it", "its", "itself", "just", "me", "more", "most",
        "my", "myself", "no", "nor", "not", "now", "of", "off", "on", "once", "only",
        "or", "other", "our", "ours", "ourselves", "out", "over", "own", "same", "she",
        "should", "so", "some", "such", "than", "that", "the", "their", "theirs", "them",
        "themselves", "then", "there", "these", "they", "this", "those", "through", "to",
        "too", "under", "until", "up", "very", "was", "we", "were", "what", "when",
        "where", "which", "while", "who", "whom", "why", "will", "with", "would", "you",
        "your", "yours", "yourself", "yourselves"
    );

    private final boolean includeBigrams;

    public TextTokenizer(boolean includeBigrams) {
        this.includeBigrams = includeBigrams;
    }

    public List<String> tokenize(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        String normalized = text.toLowerCase(Locale.ROOT)
            .replaceAll("https?://\\S+|www\\.\\S+", " __url__ ");

        List<String> unigrams = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(normalized);
        while (matcher.find()) {
            String token = matcher.group();
            if (!STOP_WORDS.contains(token)) {
                unigrams.add(token);
            }
        }

        if (!includeBigrams || unigrams.size() < 2) {
            return unigrams;
        }

        List<String> combined = new ArrayList<>(unigrams.size() * 2);
        combined.addAll(unigrams);
        for (int i = 0; i < unigrams.size() - 1; i++) {
            combined.add(unigrams.get(i) + " " + unigrams.get(i + 1));
        }
        return combined;
    }
}
