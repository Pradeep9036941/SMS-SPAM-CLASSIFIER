const state = {
    lastPrediction: null,
    lastBatchResults: [],
};

document.addEventListener("DOMContentLoaded", () => {
    initTabs();
    initSamples();
    initSingleAnalyzer();
    initBatchAnalyzer();
    initRulesAndRetrain();
    loadMetrics();
    loadHistory();
    loadRules();
    loadFeedbackCount();
});

function initTabs() {
    const buttons = document.querySelectorAll(".tab-btn");
    const panels = document.querySelectorAll(".tab-panel");

    buttons.forEach((btn) => {
        btn.addEventListener("click", () => {
            const target = btn.dataset.tab;
            buttons.forEach((b) => {
                b.classList.toggle("active", b === btn);
                b.setAttribute("aria-selected", b === btn ? "true" : "false");
            });
            panels.forEach((panel) => {
                panel.classList.toggle("active", panel.id === `tab-${target}`);
            });
        });
    });
}

function initSamples() {
    const input = document.getElementById("messageInput");
    const charCount = document.getElementById("charCount");

    document.querySelectorAll(".sample-chip").forEach((chip) => {
        chip.addEventListener("click", () => {
            input.value = chip.dataset.sample || "";
            charCount.textContent = `${input.value.length} characters`;
            input.focus();
        });
    });
}

function initSingleAnalyzer() {
    const input = document.getElementById("messageInput");
    const senderInput = document.getElementById("senderInput");
    const charCount = document.getElementById("charCount");
    const clearBtn = document.getElementById("clearBtn");
    const analyzeBtn = document.getElementById("analyzeBtn");
    const clearHistoryBtn = document.getElementById("clearHistoryBtn");

    input.addEventListener("input", () => {
        charCount.textContent = `${input.value.length} characters`;
    });

    input.addEventListener("keydown", (event) => {
        if ((event.ctrlKey || event.metaKey) && event.key === "Enter") {
            analyzeSingleMessage();
        }
    });

    clearBtn.addEventListener("click", () => {
        input.value = "";
        senderInput.value = "";
        charCount.textContent = "0 characters";
        hideError("singleError");
        document.getElementById("resultContainer").style.display = "none";
    });

    clearHistoryBtn.addEventListener("click", async () => {
        await fetch("/api/history", { method: "DELETE" });
        renderHistory([]);
    });

    document.getElementById("markSpamBtn").addEventListener("click", () => submitFeedback(true));
    document.getElementById("markHamBtn").addEventListener("click", () => submitFeedback(false));

    analyzeBtn.addEventListener("click", analyzeSingleMessage);
}

async function analyzeSingleMessage() {
    const message = document.getElementById("messageInput").value;
    const sender = document.getElementById("senderInput").value;
    const btnText = document.getElementById("btnText");
    const loader = document.getElementById("loader");
    const analyzeBtn = document.getElementById("analyzeBtn");
    const resultContainer = document.getElementById("resultContainer");

    hideError("singleError");
    document.getElementById("feedbackStatus").textContent = "";

    if (!message.trim()) {
        showError("singleError", "Please enter a message to analyze.");
        return;
    }

    setLoading(analyzeBtn, btnText, loader, true);
    resultContainer.style.display = "none";

    try {
        const response = await fetch("/predict", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ message, sender }),
        });
        const data = await response.json();

        if (!response.ok) {
            showError("singleError", data.error || "Prediction failed.");
            return;
        }

        state.lastPrediction = data;
        renderSingleResult(data);
        loadHistory();
    } catch (err) {
        showError("singleError", "Failed to connect to the server.");
    } finally {
        setLoading(analyzeBtn, btnText, loader, false);
    }
}

function renderSingleResult(data) {
    const resultContainer = document.getElementById("resultContainer");
    const resultBadge = document.getElementById("resultBadge");
    const categoryPill = document.getElementById("categoryPill");
    const riskPill = document.getElementById("riskPill");
    const ruleBanner = document.getElementById("ruleBanner");
    const spamProbText = document.getElementById("spamProbText");
    const hamProbText = document.getElementById("hamProbText");
    const spamBar = document.getElementById("spamBar");
    const hamBar = document.getElementById("hamBar");
    const urlAlertBox = document.getElementById("urlAlertBox");
    const urlFindingsList = document.getElementById("urlFindingsList");
    const signalsList = document.getElementById("signalsList");

    if (data.is_spam) {
        resultBadge.textContent = "Spam Detected";
        resultBadge.className = "result-badge badge-spam";
    } else {
        resultBadge.textContent = "Safe (Not Spam)";
        resultBadge.className = "result-badge badge-ham";
    }

    categoryPill.textContent = data.category || "Uncategorized";
    riskPill.textContent = `Risk: ${data.risk_level} (${data.confidence})`;
    spamProbText.textContent = `${data.spam_probability}%`;
    hamProbText.textContent = `${data.ham_probability}%`;
    spamBar.style.width = `${data.spam_probability}%`;
    hamBar.style.width = `${data.ham_probability}%`;

    if (data.rule_override) {
        ruleBanner.textContent = `Applied rule override: ${data.rule_override}`;
        ruleBanner.style.display = "block";
    } else {
        ruleBanner.style.display = "none";
    }

    urlFindingsList.innerHTML = "";
    if (Array.isArray(data.urls) && data.urls.length > 0 && Array.isArray(data.url_findings) && data.url_findings.length > 0) {
        data.url_findings.forEach((finding) => {
            const li = document.createElement("li");
            li.textContent = finding;
            urlFindingsList.appendChild(li);
        });
        urlAlertBox.style.display = "block";
    } else {
        urlAlertBox.style.display = "none";
    }

    signalsList.innerHTML = "";
    if (Array.isArray(data.top_signals) && data.top_signals.length > 0) {
        data.top_signals.forEach((signal) => {
            const tag = document.createElement("span");
            tag.className = `signal-tag ${signal.leans === "spam" ? "spam" : "ham"}`;
            const arrow = signal.leans === "spam" ? "spam" : "safe";
            tag.textContent = `${signal.term} (${arrow})`;
            signalsList.appendChild(tag);
        });
    } else {
        const emptyNote = document.createElement("span");
        emptyNote.className = "samples-label";
        emptyNote.textContent = "No strong vocabulary tokens matched in the model.";
        signalsList.appendChild(emptyNote);
    }

    resultContainer.style.display = "block";
}

async function submitFeedback(isSpam) {
    if (!state.lastPrediction || !state.lastPrediction.message) return;
    const statusEl = document.getElementById("feedbackStatus");
    statusEl.textContent = "Saving...";

    try {
        const response = await fetch("/api/feedback", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
                message: state.lastPrediction.message,
                is_spam: isSpam,
            }),
        });
        const data = await response.json();
        if (response.ok) {
            statusEl.textContent = `Saved! (${data.feedback_count} corrections ready to retrain)`;
            document.getElementById("feedbackCountText").textContent = data.feedback_count;
        } else {
            statusEl.textContent = data.error || "Failed to save.";
        }
    } catch (err) {
        statusEl.textContent = "Connection error.";
    }
}

async function loadHistory() {
    try {
        const response = await fetch("/api/history");
        if (!response.ok) return;
        const data = await response.json();
        renderHistory(data.history || []);
    } catch (err) {
        // Ignore
    }
}

function renderHistory(items) {
    const section = document.getElementById("historySection");
    const list = document.getElementById("historyList");
    list.innerHTML = "";

    if (!items || items.length === 0) {
        section.style.display = "none";
        return;
    }

    items.slice(0, 8).forEach((item) => {
        const li = document.createElement("li");
        li.className = "history-item";

        const msg = document.createElement("span");
        msg.className = "history-msg";
        const prefix = item.sender ? `[${item.sender}] ` : "";
        msg.textContent = `${prefix}${item.message}`;

        const badge = document.createElement("span");
        badge.className = `history-badge ${item.is_spam ? "badge-spam" : "badge-ham"}`;
        badge.textContent = `${item.prediction} · ${item.confidence}`;

        li.appendChild(msg);
        li.appendChild(badge);
        list.appendChild(li);
    });

    section.style.display = "block";
}

function initBatchAnalyzer() {
    const fileInput = document.getElementById("batchFileInput");
    const batchInput = document.getElementById("batchInput");
    const fileNameLabel = document.getElementById("batchFileName");

    fileInput.addEventListener("change", async (event) => {
        const file = event.target.files?.[0];
        if (!file) return;
        fileNameLabel.textContent = file.name;
        const text = await file.text();
        if (file.name.toLowerCase().endsWith(".csv")) {
            const lines = text.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
            const cleaned = lines
                .filter((line, idx) => !(idx === 0 && /^message\b/i.test(line)))
                .map((line) => line.replace(/^"|"$/g, ""));
            batchInput.value = cleaned.join("\n");
        } else {
            batchInput.value = text;
        }
    });

    document.getElementById("batchAnalyzeBtn").addEventListener("click", async () => {
        const rawText = batchInput.value;
        const btn = document.getElementById("batchAnalyzeBtn");
        const btnText = document.getElementById("batchBtnText");
        const loader = document.getElementById("batchLoader");
        const batchResults = document.getElementById("batchResults");

        hideError("batchError");
        batchResults.style.display = "none";

        if (!rawText.trim()) {
            showError("batchError", "Please paste messages or upload a CSV/TXT file.");
            return;
        }

        setLoading(btn, btnText, loader, true);

        try {
            const response = await fetch("/predict-batch", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ messages: rawText }),
            });
            const data = await response.json();

            if (!response.ok) {
                showError("batchError", data.error || "Batch prediction failed.");
                return;
            }

            state.lastBatchResults = data.results || [];
            renderBatchResults(data);
        } catch (err) {
            showError("batchError", "Failed to connect to the server.");
        } finally {
            setLoading(btn, btnText, loader, false);
        }
    });

    document.getElementById("exportCsvBtn").addEventListener("click", exportBatchCsv);
}

function renderBatchResults(data) {
    const batchResults = document.getElementById("batchResults");
    const summary = document.getElementById("batchSummary");
    const tbody = document.getElementById("batchTableBody");

    summary.innerHTML = `
        <span>Total: <strong>${data.total}</strong></span>
        <span>Spam: <strong style="color:#f87171">${data.spam_count}</strong></span>
        <span>Safe: <strong style="color:#34d399">${data.ham_count}</strong></span>
    `;

    tbody.innerHTML = "";
    data.results.forEach((item) => {
        const tr = document.createElement("tr");

        const tdMsg = document.createElement("td");
        tdMsg.textContent = item.message.length > 80
            ? `${item.message.slice(0, 80)}...`
            : item.message;

        const tdPred = document.createElement("td");
        const badge = document.createElement("span");
        badge.className = `history-badge ${item.is_spam ? "badge-spam" : "badge-ham"}`;
        badge.textContent = item.prediction;
        tdPred.appendChild(badge);

        const tdCat = document.createElement("td");
        tdCat.textContent = item.category || "--";

        const tdConf = document.createElement("td");
        tdConf.textContent = item.confidence;

        const tdUrl = document.createElement("td");
        tdUrl.textContent = item.has_suspicious_url ? `Suspicious (${item.url_risk_score})` : "Clean";

        tr.appendChild(tdMsg);
        tr.appendChild(tdPred);
        tr.appendChild(tdCat);
        tr.appendChild(tdConf);
        tr.appendChild(tdUrl);
        tbody.appendChild(tr);
    });

    batchResults.style.display = "block";
}

function exportBatchCsv() {
    if (!state.lastBatchResults || state.lastBatchResults.length === 0) return;
    const headers = ["message", "prediction", "category", "confidence", "risk_level", "url_risk_score"];
    const rows = [headers.join(",")];

    state.lastBatchResults.forEach((item) => {
        const vals = [
            item.message,
            item.prediction,
            item.category || "",
            item.confidence,
            item.risk_level,
            String(item.url_risk_score ?? 0),
        ].map((v) => `"${String(v).replace(/"/g, '""')}"`);
        rows.push(vals.join(","));
    });

    const blob = new Blob([rows.join("\n")], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = "spam_scan_report.csv";
    link.click();
    URL.revokeObjectURL(url);
}

function initRulesAndRetrain() {
    document.getElementById("addAllowBtn").addEventListener("click", () => addRule("allow", "allowInput"));
    document.getElementById("addBlockBtn").addEventListener("click", () => addRule("block", "blockInput"));
    document.getElementById("retrainBtn").addEventListener("click", triggerRetrain);
}

async function loadFeedbackCount() {
    try {
        const resp = await fetch("/api/feedback");
        if (!resp.ok) return;
        const data = await resp.json();
        document.getElementById("feedbackCountText").textContent = data.feedback_count ?? 0;
    } catch (err) {
        // Ignore
    }
}

async function triggerRetrain() {
    const btn = document.getElementById("retrainBtn");
    const status = document.getElementById("retrainStatus");
    btn.disabled = true;
    btn.textContent = "Retraining...";
    status.style.display = "none";

    try {
        const resp = await fetch("/api/retrain", { method: "POST" });
        const data = await resp.json();
        if (resp.ok) {
            status.textContent = `Model retrained successfully! Accuracy: ${data.metrics.accuracy}% (Feedback samples included: ${data.feedback_count})`;
            status.style.display = "block";
            loadMetrics();
        } else {
            status.textContent = data.error || "Retraining failed.";
            status.style.display = "block";
        }
    } catch (err) {
        status.textContent = "Failed to connect to server.";
        status.style.display = "block";
    } finally {
        btn.disabled = false;
        btn.textContent = "Retrain AI Model";
    }
}

async function loadRules() {
    try {
        const resp = await fetch("/api/rules");
        if (!resp.ok) return;
        renderRules(await resp.json());
    } catch (err) {
        // Ignore
    }
}

async function addRule(type, inputId) {
    const input = document.getElementById(inputId);
    const value = input.value.trim();
    if (!value) return;

    const resp = await fetch("/api/rules", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ action: "add", type, value }),
    });
    if (resp.ok) {
        input.value = "";
        renderRules(await resp.json());
    }
}

async function removeRule(type, value) {
    const resp = await fetch("/api/rules", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ action: "remove", type, value }),
    });
    if (resp.ok) {
        renderRules(await resp.json());
    }
}

function renderRules(data) {
    renderRuleList("allowList", data.allowlist || [], "allow");
    renderRuleList("blockList", data.blocklist || [], "block");
}

function renderRuleList(listId, items, type) {
    const ul = document.getElementById(listId);
    ul.innerHTML = "";
    if (items.length === 0) {
        const empty = document.createElement("li");
        empty.className = "samples-label";
        empty.textContent = "None configured.";
        ul.appendChild(empty);
        return;
    }

    items.forEach((val) => {
        const li = document.createElement("li");
        li.className = "rule-item";

        const span = document.createElement("span");
        span.textContent = val;

        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "link-btn";
        btn.textContent = "Remove";
        btn.addEventListener("click", () => removeRule(type, val));

        li.appendChild(span);
        li.appendChild(btn);
        ul.appendChild(li);
    });
}

async function loadMetrics() {
    try {
        const response = await fetch("/api/metrics");
        if (!response.ok) return;
        const data = await response.json();

        document.getElementById("metricModel").textContent = data.selected_model || "--";
        document.getElementById("metricAccuracy").textContent = `${data.accuracy}%`;
        document.getElementById("metricF1").textContent = `${data.f1_score}%`;
        if (data.dataset) {
            document.getElementById("metricDataset").textContent = `${data.dataset.total_messages.toLocaleString()} SMS`;
        }

        const tbody = document.getElementById("candidatesTableBody");
        tbody.innerHTML = "";
        (data.candidates || []).forEach((cand) => {
            const tr = document.createElement("tr");
            const isSelected = cand.name === data.selected_model;
            tr.innerHTML = `
                <td>${escapeHtml(cand.name)}${isSelected ? " <strong>(Active)</strong>" : ""}</td>
                <td>${cand.accuracy}%</td>
                <td>${cand.precision}%</td>
                <td>${cand.recall}%</td>
                <td>${cand.f1_score}%</td>
                <td>${cand.false_positives}</td>
            `;
            tbody.appendChild(tr);
        });

        renderKeywordTags("topSpamTags", data.top_keywords?.spam || [], "spam");
        renderKeywordTags("topHamTags", data.top_keywords?.ham || [], "ham");
    } catch (err) {
        // Ignore if metrics not trained yet
    }
}

function renderKeywordTags(containerId, terms, kind) {
    const container = document.getElementById(containerId);
    container.innerHTML = "";
    terms.forEach((term) => {
        const span = document.createElement("span");
        span.className = `signal-tag ${kind}`;
        span.textContent = term;
        container.appendChild(span);
    });
}

function setLoading(btn, btnText, loader, isLoading) {
    btn.disabled = isLoading;
    btnText.style.display = isLoading ? "none" : "inline";
    loader.style.display = isLoading ? "block" : "none";
}

function showError(id, msg) {
    const el = document.getElementById(id);
    el.textContent = msg;
    el.style.display = "block";
}

function hideError(id) {
    const el = document.getElementById(id);
    el.textContent = "";
    el.style.display = "none";
}

function escapeHtml(text) {
    const div = document.createElement("div");
    div.textContent = text;
    return div.innerHTML;
}
