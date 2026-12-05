package com.spamdetector.model;

import java.util.List;
import java.util.Locale;

/**
 * Classifies detected spam messages into actionable threat categories.
 */
public final class SpamCategoryClassifier {

    private static final List<String> BANKING_PHISHING_TERMS = List.of(
        "bank", "kyc", "otp", "account", "suspended", "blocked", "verify", "upi",
        "pin", "cvv", "card", "credit", "debit", "login", "password", "pan"
    );

    private static final List<String> PRIZE_SCAM_TERMS = List.of(
        "win", "won", "winner", "prize", "lottery", "jackpot", "voucher", "gift",
        "reward", "congratulations", "congrats", "claim", "selected", "lucky", "draw"
    );

    private static final List<String> JOB_CRYPTO_TERMS = List.of(
        "earn", "income", "salary", "part time", "work from home", "crypto",
        "bitcoin", "trading", "investment", "loan", "approved", "profit", "bonus"
    );

    private static final List<String> PROMO_TERMS = List.of(
        "offer", "discount", "sale", "free", "subscribe", "ringtone", "deal",
        "unlimited", "save", "off", "promo", "coupon", "order now", "shop"
    );

    private SpamCategoryClassifier() {
    }

    public static String categorize(
        String message,
        boolean isSpam,
        UrlPhishingAnalyzer.UrlReport urlReport
    ) {
        if (!isSpam) {
            return "Safe Conversation";
        }
        String lower = message == null ? "" : message.toLowerCase(Locale.ROOT);

        int bankScore = countMatches(lower, BANKING_PHISHING_TERMS) + (urlReport.hasSuspiciousUrl() ? 2 : 0);
        int prizeScore = countMatches(lower, PRIZE_SCAM_TERMS);
        int jobScore = countMatches(lower, JOB_CRYPTO_TERMS);
        int promoScore = countMatches(lower, PROMO_TERMS);

        if (bankScore >= prizeScore && bankScore >= jobScore && bankScore >= promoScore && bankScore > 0) {
            return "Banking / KYC / OTP Phishing";
        }
        if (prizeScore >= jobScore && prizeScore >= promoScore && prizeScore > 0) {
            return "Prize / Lottery / Reward Scam";
        }
        if (jobScore >= promoScore && jobScore > 0) {
            return "Job / Loan / Money Scam";
        }
        if (promoScore > 0) {
            return "Promotional / Marketing Spam";
        }
        return "Urgency / Suspicious Spam";
    }

    private static int countMatches(String lower, List<String> keywords) {
        int hits = 0;
        for (String term : keywords) {
            if (lower.contains(term)) {
                hits++;
            }
        }
        return hits;
    }
}
