package com.spamdetector.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts URLs from messages and evaluates phishing/suspicious link indicators.
 */
public final class UrlPhishingAnalyzer {

    private static final Pattern URL_EXTRACT_PATTERN = Pattern.compile(
        "(?i)\\b(?:https?://|www\\.)[^\\s<>\"']+|\\b[a-z0-9.-]+\\.(?:com|net|org|in|co|io|xyz|top|click|loan|tk|gq|ml|ga|cf|info|biz|club|link|zip|vip)(?:/[^\\s<>\"']*)?"
    );

    private static final Set<String> SHORTENERS = Set.of(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "rb.gy", "is.gd", "cutt.ly", "shorturl.at", "ow.ly", "buff.ly"
    );

    private static final Set<String> SUSPICIOUS_TLDS = Set.of(
        ".xyz", ".top", ".click", ".loan", ".tk", ".gq", ".ml", ".ga", ".cf", ".zip", ".club", ".vip", ".work"
    );

    private static final List<String> PHISHING_PATH_WORDS = List.of(
        "verify", "login", "signin", "secure", "kyc", "update", "bank", "account", "claim", "reward", "otp", "wallet", "confirm"
    );

    public record UrlReport(
        List<String> urls,
        List<String> findings,
        int riskScore,
        boolean hasSuspiciousUrl
    ) {
    }

    private UrlPhishingAnalyzer() {
    }

    public static UrlReport analyze(String message) {
        if (message == null || message.isBlank()) {
            return new UrlReport(List.of(), List.of(), 0, false);
        }

        Set<String> foundUrls = new LinkedHashSet<>();
        Matcher matcher = URL_EXTRACT_PATTERN.matcher(message);
        while (matcher.find()) {
            String raw = matcher.group().replaceAll("[.,;:!?)]+$", "");
            if (!raw.isEmpty()) {
                foundUrls.add(raw);
            }
        }

        if (foundUrls.isEmpty()) {
            return new UrlReport(List.of(), List.of(), 0, false);
        }

        Set<String> findings = new LinkedHashSet<>();
        int score = 0;

        for (String url : foundUrls) {
            String lower = url.toLowerCase(Locale.ROOT);
            String host = extractHost(lower);

            if (lower.contains("@")) {
                findings.add("URL contains '@' credential trick: " + url);
                score += 45;
            }
            if (host.matches("^(?:\\d{1,3}\\.){3}\\d{1,3}$")) {
                findings.add("Raw IP address link detected: " + host);
                score += 50;
            }
            if (SHORTENERS.contains(host)) {
                findings.add("URL shortener hides true destination: " + host);
                score += 35;
            }
            for (String tld : SUSPICIOUS_TLDS) {
                if (host.endsWith(tld)) {
                    findings.add("High-risk domain extension (" + tld + "): " + host);
                    score += 35;
                    break;
                }
            }
            if (lower.startsWith("http://")) {
                findings.add("Unencrypted HTTP link: " + url);
                score += 15;
            }
            if (host.split("\\.").length >= 4) {
                findings.add("Excessive subdomains detected: " + host);
                score += 20;
            }
            for (String word : PHISHING_PATH_WORDS) {
                if (lower.contains(word)) {
                    findings.add("Suspicious phishing keyword '" + word + "' inside link");
                    score += 20;
                    break;
                }
            }
        }

        int cappedScore = Math.min(100, score);
        boolean suspicious = cappedScore >= 30 || (!foundUrls.isEmpty() && !findings.isEmpty());
        return new UrlReport(
            new ArrayList<>(foundUrls),
            new ArrayList<>(findings),
            cappedScore,
            suspicious
        );
    }

    private static String extractHost(String lowerUrl) {
        String stripped = lowerUrl.replaceFirst("^https?://", "");
        int slashIdx = stripped.indexOf('/');
        String hostPort = slashIdx >= 0 ? stripped.substring(0, slashIdx) : stripped;
        int atIdx = hostPort.lastIndexOf('@');
        if (atIdx >= 0) {
            hostPort = hostPort.substring(atIdx + 1);
        }
        int colonIdx = hostPort.indexOf(':');
        return colonIdx >= 0 ? hostPort.substring(0, colonIdx) : hostPort;
    }
}
