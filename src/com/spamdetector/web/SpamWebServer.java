package com.spamdetector.web;

import com.spamdetector.service.FeedbackStore;
import com.spamdetector.service.RuleAndHistoryStore;
import com.spamdetector.service.SpamDetectorService;
import com.spamdetector.util.JsonUtil;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pure-Java HTTP server serving the Spam Detection System UI and REST API.
 */
public class SpamWebServer {

    private static final int MAX_BATCH_SIZE = 200;

    private final SpamDetectorService detector;
    private final Path dataDir;
    private final FeedbackStore feedbackStore;
    private final RuleAndHistoryStore ruleAndHistoryStore;
    private final Path webIndexFile;
    private final Path staticDir;
    private final HttpServer server;
    private final ExecutorService executor;

    public SpamWebServer(int port, Path modelDir, Path webDir, Path staticDir) throws IOException {
        this(port, Path.of("data"), modelDir, webDir, staticDir);
    }

    public SpamWebServer(int port, Path dataDir, Path modelDir, Path webDir, Path staticDir) throws IOException {
        this.dataDir = dataDir;
        this.detector = new SpamDetectorService(modelDir);
        this.feedbackStore = new FeedbackStore(dataDir);
        this.ruleAndHistoryStore = new RuleAndHistoryStore(dataDir);
        this.webIndexFile = webDir.resolve("index.html");
        this.staticDir = staticDir.normalize();

        if (!detector.isReady()) {
            System.out.println(
                "Warning: Trained model artifacts not found in '" + modelDir
                    + "'. Run TrainModel first."
            );
        }

        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.executor = Executors.newFixedThreadPool(8);
        this.server.setExecutor(this.executor);
        registerRoutes();
    }

    public static void main(String[] args) throws IOException {
        int port = 5000;
        String portEnv = System.getenv("PORT");
        if (portEnv != null && !portEnv.isBlank()) {
            port = Integer.parseInt(portEnv.trim());
        }
        String modelDir = System.getenv().getOrDefault("SPAM_MODEL_DIR", "models");
        String dataDir = System.getenv().getOrDefault("SPAM_DATA_DIR", "data");

        SpamWebServer webServer = new SpamWebServer(
            port,
            Path.of(dataDir),
            Path.of(modelDir),
            Path.of("web"),
            Path.of("static")
        );
        webServer.start();
        System.out.println("AI Spam Detection System running at http://127.0.0.1:" + webServer.getPort() + "/");
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
        executor.shutdownNow();
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    private void registerRoutes() {
        server.createContext("/", this::handleRootOrStatic);
        server.createContext("/static/", this::handleStaticAsset);
        server.createContext("/health", this::handleHealth);
        server.createContext("/api/metrics", this::handleMetrics);
        server.createContext("/predict", this::handlePredict);
        server.createContext("/predict-batch", this::handlePredictBatch);
        server.createContext("/api/feedback", this::handleFeedback);
        server.createContext("/api/retrain", this::handleRetrain);
        server.createContext("/api/rules", this::handleRules);
        server.createContext("/api/history", this::handleHistory);
    }

    private void handleRootOrStatic(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed."));
            return;
        }

        String path = exchange.getRequestURI().getPath();
        if (!"/".equals(path) && !"/index.html".equals(path)) {
            sendJson(exchange, 404, Map.of("error", "Not found."));
            return;
        }

        if (!Files.exists(webIndexFile)) {
            sendJson(exchange, 500, Map.of("error", "UI template missing."));
            return;
        }

        byte[] bytes = Files.readAllBytes(webIndexFile);
        sendBytes(exchange, 200, "text/html; charset=utf-8", bytes);
    }

    private void handleStaticAsset(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed."));
            return;
        }

        String reqPath = exchange.getRequestURI().getPath();
        String relative = reqPath.substring("/static/".length());
        Path resolved = staticDir.resolve(relative).normalize();
        if (!resolved.startsWith(staticDir) || !Files.exists(resolved) || Files.isDirectory(resolved)) {
            sendJson(exchange, 404, Map.of("error", "Static asset not found."));
            return;
        }

        String contentType = "application/octet-stream";
        if (relative.endsWith(".css")) {
            contentType = "text/css; charset=utf-8";
        } else if (relative.endsWith(".js")) {
            contentType = "application/javascript; charset=utf-8";
        }

        sendBytes(exchange, 200, contentType, Files.readAllBytes(resolved));
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed."));
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "ok");
        body.put("model_loaded", detector.isReady());
        body.put("feedback_count", feedbackStore.count());
        sendJson(exchange, 200, body);
    }

    private void handleMetrics(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed."));
            return;
        }
        String json = detector.getMetricsJson();
        if (json == null || json.isBlank()) {
            sendJson(exchange, 404, Map.of("error", "Model metrics unavailable. Run TrainModel first."));
            return;
        }
        sendBytes(exchange, 200, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    private void handlePredict(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed."));
            return;
        }
        if (!detector.isReady()) {
            sendJson(exchange, 503, Map.of("error", "Model not trained yet. Run TrainModel first."));
            return;
        }

        Map<String, Object> payload = parseJsonBody(exchange);
        if (payload == null) {
            return;
        }

        Object rawMessage = payload.get("message");
        if (!(rawMessage instanceof String message) || message.trim().isEmpty()) {
            sendJson(exchange, 400, Map.of("error", "Message is empty."));
            return;
        }

        String sender = payload.get("sender") instanceof String s ? s : "";
        Map<String, Object> prediction = detector.predict(message, sender, ruleAndHistoryStore);
        ruleAndHistoryStore.recordHistory(prediction, sender);
        sendJson(exchange, 200, prediction);
    }

    private void handlePredictBatch(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed."));
            return;
        }
        if (!detector.isReady()) {
            sendJson(exchange, 503, Map.of("error", "Model not trained yet. Run TrainModel first."));
            return;
        }

        Map<String, Object> payload = parseJsonBody(exchange);
        if (payload == null) {
            return;
        }

        Object rawMessages = payload.get("messages");
        List<String> messages = new ArrayList<>();
        if (rawMessages instanceof String text) {
            for (String line : text.split("\\R")) {
                if (!line.trim().isEmpty()) {
                    messages.add(line.trim());
                }
            }
        } else if (rawMessages instanceof List<?> list) {
            for (Object item : list) {
                if (item != null && !item.toString().trim().isEmpty()) {
                    messages.add(item.toString().trim());
                }
            }
        } else {
            sendJson(
                exchange,
                400,
                Map.of("error", "Provide 'messages' as a list of strings or newline-separated text.")
            );
            return;
        }

        if (messages.isEmpty()) {
            sendJson(exchange, 400, Map.of("error", "No valid non-empty messages provided."));
            return;
        }
        if (messages.size() > MAX_BATCH_SIZE) {
            sendJson(
                exchange,
                400,
                Map.of("error", "Batch size exceeds limit of " + MAX_BATCH_SIZE + " messages.")
            );
            return;
        }

        sendJson(exchange, 200, detector.predictBatch(messages, ruleAndHistoryStore));
    }

    private void handleFeedback(HttpExchange exchange) throws IOException {
        if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 200, Map.of("feedback_count", feedbackStore.count()));
            return;
        }
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed."));
            return;
        }

        Map<String, Object> payload = parseJsonBody(exchange);
        if (payload == null) {
            return;
        }

        Object rawMessage = payload.get("message");
        Object rawIsSpam = payload.get("is_spam");
        if (!(rawMessage instanceof String message) || message.trim().isEmpty()) {
            sendJson(exchange, 400, Map.of("error", "Message cannot be empty."));
            return;
        }
        if (!(rawIsSpam instanceof Boolean isSpam)) {
            sendJson(exchange, 400, Map.of("error", "Provide 'is_spam' as true or false."));
            return;
        }

        feedbackStore.addFeedback(message, isSpam);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("saved", true);
        resp.put("feedback_count", feedbackStore.count());
        sendJson(exchange, 200, resp);
    }

    private void handleRetrain(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed."));
            return;
        }

        try {
            Map<String, Object> metrics = detector.retrain(dataDir);
            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("retrained", true);
            resp.put("feedback_count", feedbackStore.count());
            resp.put("metrics", metrics);
            sendJson(exchange, 200, resp);
        } catch (Exception e) {
            sendJson(exchange, 500, Map.of("error", "Retraining failed: " + e.getMessage()));
        }
    }

    private void handleRules(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if ("GET".equalsIgnoreCase(method)) {
            sendJson(exchange, 200, ruleAndHistoryStore.getRules());
            return;
        }
        if (!"POST".equalsIgnoreCase(method)) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed."));
            return;
        }

        Map<String, Object> payload = parseJsonBody(exchange);
        if (payload == null) {
            return;
        }

        String action = payload.get("action") instanceof String a ? a : "add";
        String type = payload.get("type") instanceof String t ? t : "";
        String value = payload.get("value") instanceof String v ? v : "";

        try {
            if ("remove".equalsIgnoreCase(action)) {
                ruleAndHistoryStore.removeRule(type, value);
            } else {
                ruleAndHistoryStore.addRule(type, value);
            }
            sendJson(exchange, 200, ruleAndHistoryStore.getRules());
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, Map.of("error", e.getMessage()));
        }
    }

    private void handleHistory(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if ("GET".equalsIgnoreCase(method)) {
            sendJson(exchange, 200, Map.of("history", ruleAndHistoryStore.getHistory()));
            return;
        }
        if ("DELETE".equalsIgnoreCase(method)) {
            ruleAndHistoryStore.clearHistory();
            sendJson(exchange, 200, Map.of("cleared", true));
            return;
        }
        sendJson(exchange, 405, Map.of("error", "Method not allowed."));
    }

    private Map<String, Object> parseJsonBody(HttpExchange exchange) throws IOException {
        try {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            return body.isBlank() ? Map.of() : JsonUtil.parseObject(body);
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, Map.of("error", "Invalid JSON payload."));
            return null;
        }
    }

    private static void sendJson(HttpExchange exchange, int statusCode, Object payload) throws IOException {
        byte[] bytes = JsonUtil.stringify(payload).getBytes(StandardCharsets.UTF_8);
        sendBytes(exchange, statusCode, "application/json; charset=utf-8", bytes);
    }

    private static void sendBytes(HttpExchange exchange, int statusCode, String contentType, byte[] bytes)
        throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentType);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
