<div align="center">

# 🛡️ AI SMS Spam Detection System

**Pure-Java NLP & Naive Bayes Classifier with a Glassmorphism Web Dashboard & Offline Android App**

![Java](https://img.shields.io/badge/Java-17%2B-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Android](https://img.shields.io/badge/Android-SDK%2034-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Accuracy](https://img.shields.io/badge/Accuracy-99.01%25-10B981?style=for-the-badge)
![Zero Dependencies](https://img.shields.io/badge/Core%20Engine-Zero%20External%20Libs-8B5CF6?style=for-the-badge)

<p>
  An end-to-end AI-powered SMS &amp; message spam detection system built entirely in <b>pure Java</b> — featuring a custom TF-IDF + Multinomial Naive Bayes engine trained on the <b>UCI SMS Spam Collection</b> (5,574 messages) with <b>99.01% accuracy</b>, a built-in interactive web dashboard, and an offline Android mobile app with optional live SMS shield alerts.
</p>

</div>

---

## ✨ Key Highlights

- **Pure-Java NLP & ML Engine (Zero External Dependencies):** Custom tokenizer (URL normalization, English stop-word filtering, unigrams & bigrams), sublinear L2-normalized `TfidfVectorizer`, and Multinomial / Complement Naive Bayes classifiers.
- **99.01% Holdout Accuracy:** Automated training pipeline (`TrainModel`) benchmarks multiple classifiers and exports the best model along with evaluation metrics.
- **Explainable AI Signals:** Every prediction breaks down **Spam vs. Safe probabilities**, **Risk Level** (`High` / `Medium` / `Low`), and the **top trigger tokens** that drove the classification.
- **Glassmorphism Web App (`SpamWebServer`):** Built on JDK's `com.sun.net.httpserver.HttpServer` with **Single Message**, **Batch Analyzer**, and **Model Insights** tabs.
- **Offline Android App (`android-app/`):** Material 3 dark UI bundling `spam_classifier.ser` directly in `assets/` for instant offline detection, plus an optional **Auto SMS Shield** (`BroadcastReceiver`) that scans incoming texts and sends local spam alerts.

---

## 🏗️ System Architecture

### 1️⃣ Java Training & Evaluation Pipeline

```mermaid
graph TD
    A["UCI SMS Spam Collection (5,574 SMS)"] -->|80/20 Stratified Split| B["TextTokenizer (Unigrams + Bigrams)"]
    B -->|Sublinear TF-IDF| C["TfidfVectorizer (8,237 Features)"]
    C -->|Benchmark Classifiers| D["Multinomial & Complement Naive Bayes"]
    D -->|Best F1 & Lowest FP| E["models/spam_classifier.ser + metrics.json"]
```

### 2️⃣ Dual Deployment: Web Dashboard & Offline Android App

```mermaid
graph LR
    Model[("spam_classifier.ser")] --> Web["SpamWebServer (Port 5000)"]
    Model --> Android["OfflineSpamEngine (Android Assets)"]
    Web --> UI["Browser UI: Single / Batch / Insights"]
    Android --> AppUI["Android Material 3 UI"]
    Android --> Shield["SmsReceiver: Live Incoming SMS Alerts"]
```

---

## 📊 Model Benchmark Results

Evaluated on a 20% stratified holdout test split (`1,114` messages from `5,574` total):

| Classifier | Accuracy | Precision | Recall | F1 Score | False Positives | False Negatives |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **Multinomial Naive Bayes (`alpha=0.1`)** 🏆 | **99.01%** | **99.29%** | **93.29%** | **96.20%** | **1** | **10** |
| Multinomial Naive Bayes (`alpha=0.5`) | 98.29% | 100.00% | 87.25% | 93.19% | 0 | 19 |
| Multinomial Naive Bayes (`alpha=1.0`) | 98.03% | 100.00% | 85.23% | 92.03% | 0 | 22 |
| Complement Naive Bayes (`alpha=0.5`) | 97.85% | 89.31% | 95.30% | 92.21% | 17 | 7 |

---

## 📂 Project Structure

```text
SMS-SPAM-CLASSIFIER/
├── src/com/spamdetector/
│   ├── cli/TrainModel.java               # Dataset download, training & model selection
│   ├── model/
│   │   ├── DatasetLoader.java            # UCI dataset downloader & stratified splitter
│   │   ├── NaiveBayesClassifier.java     # Multinomial & Complement Naive Bayes
│   │   ├── TextTokenizer.java            # Stop-word removal, URL & n-gram tokenizer
│   │   ├── TfidfVectorizer.java          # L2-normalized sublinear TF-IDF vectorizer
│   │   └── TrainedModelBundle.java       # Serializable vectorizer + classifier bundle
│   ├── service/SpamDetectorService.java  # Single/batch inference & token explainability
│   ├── test/SpamDetectorTest.java        # Pure-Java unit & live HTTP API test suite
│   ├── util/JsonUtil.java                # Lightweight zero-dependency JSON parser/writer
│   └── web/SpamWebServer.java            # Built-in HTTP server & REST API
├── web/index.html                        # Interactive glassmorphism web dashboard
├── static/
│   ├── style.css                         # Dark glassmorphism styles
│   └── app.js                            # Single, batch & insights frontend logic
└── android-app/                          # Offline Android mobile application (Java 17)
    ├── app/src/main/assets/              # Pre-bundled spam_classifier.ser & metrics.json
    ├── app/src/main/java/com/spamdetector/
    │   ├── app/
    │   │   ├── MainActivity.java         # Material 3 scanner UI & Auto SMS Shield toggle
    │   │   ├── OfflineSpamEngine.java    # On-device inference engine
    │   │   ├── SmsReceiver.java          # Incoming SMS BroadcastReceiver
    │   │   └── SpamAlertNotifier.java    # Local high-priority spam notification helper
    │   └── model/                        # Shared pure-Java NLP & Naive Bayes classes
    └── app/src/test/java/                # Android JUnit verification tests
```

---

## 🚀 Quick Start

### Prerequisites
- **Java JDK 17+** (for the trainer, tests, and web server)
- **Android Studio / Android SDK 34** (optional, for building the Android APK)

### A. Run the Java Web App

1. **Compile:**
   ```powershell
   mkdir out -Force | Out-Null
   $files = Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName }
   javac --release 17 -d out $files
   ```

2. **Train the AI Model:**
   ```powershell
   java -cp out com.spamdetector.cli.TrainModel
   ```
   *(Downloads the UCI SMS Spam Collection into `data/` and exports `models/spam_classifier.ser` & `models/metrics.json`.)*

3. **Launch the Web Dashboard:**
   ```powershell
   java -cp out com.spamdetector.web.SpamWebServer
   ```
   Open **http://127.0.0.1:5000/** in your browser.

4. **Run the Automated Test Suite:**
   ```powershell
   java -cp out com.spamdetector.test.SpamDetectorTest
   ```

---

### B. Build the Android App

```powershell
cd android-app
.\gradlew.bat testDebugUnitTest assembleDebug
```

The APK will be output to `android-app/app/build/outputs/apk/debug/app-debug.apk`.
You can also open the `android-app/` folder directly in **Android Studio** and click **Run**.

---

## 🔌 REST API Reference

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/health` | Service and model readiness check |
| `GET` | `/api/metrics` | Accuracy, precision, recall, F1, confusion matrix & top keywords |
| `POST` | `/predict` | Classify a single message (`{"message": "..."}`) |
| `POST` | `/predict-batch` | Classify multiple messages (`{"messages": ["...", "..."]}` or newline text) |

---

## 🙌 Acknowledgements

- Inspired by [iamnitishpattar/SMS-spam-classifier](https://github.com/iamnitishpattar/SMS-spam-classifier)
- Trained on the [UCI SMS Spam Collection Dataset](https://archive.ics.uci.edu/ml/datasets/SMS+Spam+Collection)
