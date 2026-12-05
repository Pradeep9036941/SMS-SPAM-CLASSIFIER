const state = {
    history: [],
};

document.addEventListener("DOMContentLoaded", () => {
    initTabs();
    initSamples();
    initSingleAnalyzer();
    initBatchAnalyzer();
    loadMetrics();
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
        charCount.textContent = "0 characters";
        hideError("singleError");
        document.getElementById("resultContainer").style.display = "none";
    });

    clearHistoryBtn.addEventListener("click", () => {
        state.history = [];
        renderHistory();
    });

    analyzeBtn.addEventListener("click", analyzeSingleMessage);
}

async function analyzeSingleMessage() {
    const message = document.getElementById("messageInput").value;
    const btnText = document.getElementById("btnText");
    const loader = document.getElementById("loader");
    const analyzeBtn = document.getElementById("analyzeBtn");
    const resultContainer = document.getElementById("resultContainer");

    hideError("singleError");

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
            body: JSON.stringify({ message }),
        });
        const data = await response.json();

        if (!response.ok) {
            showError("singleError", data.error || "Prediction failed.");
            return;
        }

        renderSingleResult(data);
        addToHistory(data);
    } catch (err) {
        showError("singleError", "Failed to connect to the server.");
    } finally {
        setLoading(analyzeBtn, btnText, loader, false);
    }
}

function renderSingleResult(data) {
    const resultContainer = document.getElementById("resultContainer");
    const resultBadge = document.getElementById("resultBadge");
    const riskPill = document.getElementById("riskPill");
    const spamProbText = document.getElementById("spamProbText");
    const hamProbText = document.getElementById("hamProbText");
    const spamBar = document.getElementById("spamBar");
    const hamBar = document.getElementById("hamBar");
    const signalsList = document.getElementById("signalsList");

    if (data.is_spam) {
        resultBadge.textContent = "Spam Detected";
        resultBadge.className = "result-badge badge-spam";
    } else {
        resultBadge.textContent = "Safe (Not Spam)";
        resultBadge.className = "result-badge badge-ham";
    }

    riskPill.textContent = `Risk: ${data.risk_level} (${data.confidence})`;
    spamProbText.textContent = `${data.spam_probability}%`;
    hamProbText.textContent = `${data.ham_probability}%`;
    spamBar.style.width = `${data.spam_probability}%`;
    hamBar.style.width = `${data.ham_probability}%`;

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

function addToHistory(data) {
    state.history.unshift(data);
    if (state.history.length > 6) {
        state.history.pop();
    }
    renderHistory();
}

function renderHistory() {
    const section = document.getElementById("historySection");
    const list = document.getElementById("historyList");
    list.innerHTML = "";

    if (state.history.length === 0) {
        section.style.display = "none";
        return;
    }

    state.history.forEach((item) => {
        const li = document.createElement("li");
        li.className = "history-item";

        const msg = document.createElement("span");
        msg.className = "history-msg";
        msg.textContent = item.message;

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
    document.getElementById("batchAnalyzeBtn").addEventListener("click", async () => {
        const rawText = document.getElementById("batchInput").value;
        const btn = document.getElementById("batchAnalyzeBtn");
        const btnText = document.getElementById("batchBtnText");
        const loader = document.getElementById("batchLoader");
        const batchResults = document.getElementById("batchResults");

        hideError("batchError");
        batchResults.style.display = "none";

        if (!rawText.trim()) {
            showError("batchError", "Please paste at least one message.");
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

            renderBatchResults(data);
        } catch (err) {
            showError("batchError", "Failed to connect to the server.");
        } finally {
            setLoading(btn, btnText, loader, false);
        }
    });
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
        tdMsg.textContent = item.message.length > 90
            ? `${item.message.slice(0, 90)}...`
            : item.message;

        const tdPred = document.createElement("td");
        const badge = document.createElement("span");
        badge.className = `history-badge ${item.is_spam ? "badge-spam" : "badge-ham"}`;
        badge.textContent = item.prediction;
        tdPred.appendChild(badge);

        const tdConf = document.createElement("td");
        tdConf.textContent = item.confidence;

        const tdRisk = document.createElement("td");
        tdRisk.textContent = item.risk_level;

        tr.appendChild(tdMsg);
        tr.appendChild(tdPred);
        tr.appendChild(tdConf);
        tr.appendChild(tdRisk);
        tbody.appendChild(tr);
    });

    batchResults.style.display = "block";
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
