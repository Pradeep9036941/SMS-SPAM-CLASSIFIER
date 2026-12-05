package com.spamdetector.test;

import com.spamdetector.cli.TrainModel;
import com.spamdetector.model.UrlPhishingAnalyzer;
import com.spamdetector.service.FeedbackStore;
import com.spamdetector.service.RuleAndHistoryStore;
import com.spamdetector.service.SpamDetectorService;
import com.spamdetector.util.JsonUtil;
import com.spamdetector.web.SpamWebServer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java automated test suite covering ML training, URL analysis, categories, rules, feedback, and HTTP API.
 */
public final class SpamDetectorTest {

    private static final List<String> SAMPLE_ROWS = List.of(
        "ham\tHey are we still meeting for lunch today at 1pm?",
        "ham\tI will call you once I reach home after work.",
        "ham\tPlease send me the notes from today's lecture.",
        "ham\tHappy birthday! Hope you have a wonderful day ahead.",
        "ham\tCan you pick up some milk and bread on your way back?",
        "ham\tThe team meeting is moved to 3 PM in conference room A.",
        "ham\tThanks for helping me finish the assignment on time.",
        "ham\tLet me know when you get to the train station.",
        "ham\tAre you coming to the football match this weekend?",
        "ham\tGood morning! Don't forget your umbrella, it might rain.",
        "spam\tURGENT! You have WON a FREE $1000 prize! Claim now!",
        "spam\tCongratulations! Call 0800-555-0199 to collect your free reward.",
        "spam\tWINNER! Claim your free cash bonus today by replying WIN.",
        "spam\tFree entry in 2 a wkly comp to win FA Cup final tkts. Text WIN now.",
        "spam\tYour account is suspended. Verify your bank details immediately!",
        "spam\tHot deals! Click here to claim your free gift voucher worth $500.",
        "spam\tAct now! Limited time offer to win free cash prizes every week.",
        "spam\tURGENT mobile reward! Reply CLAIM to receive your free phone.",
        "spam\tYou are selected for a free cash prize. Call 09061701461 now!",
        "spam\tWin a brand new car! Text FREE to 80082 to claim your prize."
    );

    private SpamDetectorTest() {
    }

    public static void main(String[] args) throws Exception {
        Path tempDir = Files.createTempDirectory("spam-detector-test-");
        SpamWebServer server = null;
        try {
            Path dataDir = tempDir.resolve("data");
            Path modelDir = tempDir.resolve("models");
            Files.createDirectories(dataDir);
            Path dataFile = dataDir.resolve("SMSSpamCollection");
            Files.writeString(dataFile, String.join("\n", SAMPLE_ROWS), StandardCharsets.UTF_8);

            // 1. Test training pipeline
            Map<String, Object> metrics = TrainModel.trainAndSave(dataFile, null, modelDir);
            assertTrue(metrics.containsKey("selected_model"), "Metrics should include selected_model");

            // 2. Test SpamDetectorService predictions & categories
            SpamDetectorService service = new SpamDetectorService(modelDir);
            assertTrue(service.isReady(), "Detector service should load trained model");

            Map<String, Object> spamRes = service.predict("URGENT! Claim your FREE cash prize now!");
            assertEquals("Spam", spamRes.get("prediction"), "Expected Spam prediction");
            assertEquals(Boolean.TRUE, spamRes.get("is_spam"), "Expected is_spam=true");
            assertEquals("Prize / Lottery / Reward Scam", spamRes.get("category"), "Expected prize scam category");

            Map<String, Object> phishingRes = service.predict("Your bank KYC is blocked. Verify at http://bit.ly/kyc-login");
            assertEquals("Spam", phishingRes.get("prediction"), "Expected newly typed phishing link to be flagged");
            assertEquals(Boolean.TRUE, phishingRes.get("has_suspicious_url"), "Expected suspicious URL flag");

            Map<String, Object> hamRes = service.predict("Hey, see you at the meeting tomorrow morning.");
            assertEquals("Not Spam", hamRes.get("prediction"), "Expected Not Spam prediction");
            assertEquals(Boolean.FALSE, hamRes.get("is_spam"), "Expected is_spam=false");

            // 3. Test UrlPhishingAnalyzer directly
            UrlPhishingAnalyzer.UrlReport ipReport = UrlPhishingAnalyzer.analyze("Login at http://192.168.1.55/verify");
            assertTrue(ipReport.hasSuspiciousUrl(), "IP link should be flagged suspicious");
            assertTrue(ipReport.riskScore() >= 50, "IP link should carry high risk score");

            // 4. Test Allowlist / Blocklist & FeedbackStore
            RuleAndHistoryStore ruleStore = new RuleAndHistoryStore(dataDir);
            ruleStore.addRule("allow", "Mom");
            Map<String, Object> allowedRes = service.predict("Claim free voucher now!", "Mom", ruleStore);
            assertEquals("Not Spam", allowedRes.get("prediction"), "Allowlisted sender should override to Not Spam");

            FeedbackStore feedbackStore = new FeedbackStore(dataDir);
            feedbackStore.addFeedback("Custom newly typed scam otp verify link", true);
            assertEquals(1, feedbackStore.count(), "Feedback count should be 1");

            // 5. Test JsonUtil roundtrip
            String serialized = JsonUtil.stringify(Map.of("msg", "hello \"world\"\nline2", "ok", true));
            Map<String, Object> parsed = JsonUtil.parseObject(serialized);
            assertEquals("hello \"world\"\nline2", parsed.get("msg"), "JSON string roundtrip mismatch");
            assertEquals(Boolean.TRUE, parsed.get("ok"), "JSON boolean roundtrip mismatch");

            // 6. Test live HTTP API endpoints (predict, batch, rules, history, feedback)
            server = new SpamWebServer(0, dataDir, modelDir, Path.of("web"), Path.of("static"));
            server.start();
            String baseUrl = "http://127.0.0.1:" + server.getPort();
            HttpClient client = HttpClient.newHttpClient();

            HttpResponse<String> healthResp = client.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/health")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, healthResp.statusCode(), "GET /health should return 200");
            assertEquals(Boolean.TRUE, JsonUtil.parseObject(healthResp.body()).get("model_loaded"), "model_loaded=true");

            HttpResponse<String> badPredict = client.send(
                HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/predict"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"message\":\"   \"}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(400, badPredict.statusCode(), "Empty message should return 400");

            HttpResponse<String> okPredict = client.send(
                HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/predict"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"message\":\"Congratulations! You won a free prize, call now!\",\"sender\":\"Unknown\"}"
                    ))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, okPredict.statusCode(), "Valid /predict should return 200");
            Map<String, Object> okJson = JsonUtil.parseObject(okPredict.body());
            assertEquals("Spam", okJson.get("prediction"), "API should classify spam");
            assertTrue(okJson.containsKey("category"), "API response should include category");

            HttpResponse<String> historyResp = client.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/history")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, historyResp.statusCode(), "GET /api/history should return 200");

            HttpResponse<String> rulesResp = client.send(
                HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/rules"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"action\":\"add\",\"type\":\"block\",\"value\":\"scamdomain.xyz\"}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, rulesResp.statusCode(), "POST /api/rules should return 200");

            HttpResponse<String> feedbackResp = client.send(
                HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/feedback"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"message\":\"New unseen spam test\",\"is_spam\":true}"))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, feedbackResp.statusCode(), "POST /api/feedback should return 200");

            HttpResponse<String> batchResp = client.send(
                HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/predict-batch"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"messages\":[\"WINNER! Claim your free cash prize!\",\"Send me the meeting notes.\"]}"
                    ))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, batchResp.statusCode(), "POST /predict-batch should return 200");
            Map<String, Object> batchJson = JsonUtil.parseObject(batchResp.body());
            assertEquals(2L, batchJson.get("total"), "Batch total should be 2");
            assertEquals(1L, batchJson.get("spam_count"), "Batch spam_count should be 1");
            assertEquals(1L, batchJson.get("ham_count"), "Batch ham_count should be 1");

            System.out.println("ALL JAVA TESTS PASSED (6/6 suites).");
        } finally {
            if (server != null) {
                server.stop();
            }
            deleteRecursively(tempDir);
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " | Expected: " + expected + ", Actual: " + actual);
        }
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            for (Path p : stream.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }
}
