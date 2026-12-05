package com.spamdetector.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts normalized unigrams, bigrams, and structural spam-signal tokens from text messages.
 */
public class TextTokenizer implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[a-z0-9_]{2,}|[£$€₹!?%]");
    private static final Pattern URL_PATTERN = Pattern.compile(
        "(?i)\\b(?:https?://|www\\.)\\S+|\\b[a-z0-9-]+\\.(?:com|net|org|in|co|io|xyz|top|click|loan|tk|gq|info|biz|club|link)\\b(?:/\\S*)?"
    );
    private static final Pattern SHORTENER_PATTERN = Pattern.compile(
        "(?i)\\b(?:bit\\.ly|tinyurl\\.com|t\\.co|goo\\.gl|rb\\.gy|is\\.gd|cutt\\.ly|shorturl\\.at|ow\\.ly)\\b"
    );
    private static final Pattern IP_URL_PATTERN = Pattern.compile(
        "(?i)(?:https?://)?(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d+)?(?:/\\S*)?"
    );
    private static final Pattern PHONE_PATTERN = Pattern.compile(
        "(?:\\+?\\d[\\d\\s-]{7,}\\d|\\b08\\d{2,}\\b|\\b\\d{5,6}\\b)"
    );
    private static final Pattern MONEY_PATTERN = Pattern.compile(
        "(?i)(?:[£$€₹]\\s*\\d+|\\b(?:rs\\.?|inr|usd|rupees?|dollars?|cash|lakh|crore)\\b)"
    );
    private static final Pattern ALL_CAPS_WORD = Pattern.compile("\\b[A-Z]{3,}\\b");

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

        List<String> structuralTokens = extractStructuralTokens(text);

        String normalized = text.toLowerCase(Locale.ROOT)
            .replaceAll("(?i)\\b(?:https?://|www\\.)\\S+", " __url__ ");

        List<String> unigrams = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(normalized);
        while (matcher.find()) {
            String token = matcher.group();
            if (!STOP_WORDS.contains(token)) {
                unigrams.add(token);
                String deobfuscated = deobfuscateToken(token);
                if (!deobfuscated.equals(token) && !STOP_WORDS.contains(deobfuscated)) {
                    unigrams.add(deobfuscated);
                }
            }
        }

        List<String> combined = new ArrayList<>(unigrams.size() * 2 + structuralTokens.size());
        combined.addAll(unigrams);
        if (includeBigrams && unigrams.size() >= 2) {
            for (int i = 0; i < unigrams.size() - 1; i++) {
                combined.add(unigrams.get(i) + " " + unigrams.get(i + 1));
            }
        }
        combined.addAll(structuralTokens);
        return combined;
    }

    private static List<String> extractStructuralTokens(String rawText) {
        List<String> tokens = new ArrayList<>();
        if (URL_PATTERN.matcher(rawText).find()) {
            tokens.add("__has_url__");
        }
        if (SHORTENER_PATTERN.matcher(rawText).find()) {
            tokens.add("__shortener_url__");
        }
        if (IP_URL_PATTERN.matcher(rawText).find()) {
            tokens.add("__ip_url__");
        }
        if (PHONE_PATTERN.matcher(rawText).find()) {
            tokens.add("__has_phone__");
        }
        if (MONEY_PATTERN.matcher(rawText).find()) {
            tokens.add("__has_money__");
        }
        if (rawText.contains("%")) {
            tokens.add("__has_percent__");
        }

        int exclaimCount = 0;
        for (int i = 0; i < rawText.length(); i++) {
            if (rawText.charAt(i) == '!') {
                exclaimCount++;
            }
        }
        if (exclaimCount >= 2) {
            tokens.add("__multi_exclaim__");
        }

        int capsCount = 0;
        Matcher capsMatcher = ALL_CAPS_WORD.matcher(rawText);
        while (capsMatcher.find()) {
            capsCount++;
        }
        if (capsCount >= 2) {
            tokens.add("__all_caps_words__");
        }
        return tokens;
    }

    private static String deobfuscateToken(String token) {
        if (token.length() < 3 || token.startsWith("__")) {
            return token;
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (Character.isLetter(c)) hasLetter = true;
            if (Character.isDigit(c)) hasDigit = true;
        }
        if (!hasLetter || !hasDigit) {
            return token;
        }
        return token
            .replace('0', 'o')
            .replace('1', 'i')
            .replace('3', 'e')
            .replace('4', 'a')
            .replace('5', 's')
            .replace('7', 't');
    }
}
