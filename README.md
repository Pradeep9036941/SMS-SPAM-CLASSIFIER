<div align="center">

# 🛡️ AI SMS Spam Detection System

**Pure-Java NLP & Naive Bayes Classifier with a Glassmorphism Web Dashboard & Offline Android App**

![Java](https://img.shields.io/badge/Java-17%2B-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Android](https://img.shields.io/badge/Android-SDK%2034-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Accuracy](https://img.shields.io/badge/Accuracy-99.19%25-10B981?style=for-the-badge)
![Zero Dependencies](https://img.shields.io/badge/Core%20Engine-Zero%20External%20Libs-8B5CF6?style=for-the-badge)

<p>
  An end-to-end AI-powered SMS &amp; message spam detection system built entirely in <b>pure Java</b> — featuring a custom TF-IDF + Multinomial Naive Bayes engine trained on the <b>UCI SMS Spam Collection</b> (5,574 messages) with <b>99.19% accuracy</b>, phishing URL analysis, live feedback retraining, a built-in interactive web dashboard, and an offline Android mobile app with Share-to-Scan &amp; live SMS shield alerts.
</p>

</div>

---

## ✨ Key Highlights

- **Pure-Java NLP & ML Engine (Zero External Dependencies):** Custom tokenizer (URL/phone/money/caps meta-tokens, leetspeak de-obfuscation, English stop-word filtering, unigrams & bigrams), sublinear L2-normalized `TfidfVectorizer`, and Multinomial / Complement Naive Bayes classifiers.
- **99.19% Holdout Accuracy:** Automated training pipeline (`TrainModel`) benchmarks multiple classifiers and exports the best model along with evaluation metrics.
- **Phishing Link & URL Scanner (`UrlPhishingAnalyzer`):** Detects raw IP links, URL shorteners (`bit.ly`, `tinyurl`), `@` credential tricks, risky TLDs, and phishing path keywords.
- **Spam Category Tagging (`SpamCategoryClassifier`):** Classifies threats into *Banking / KYC / OTP Phishing*, *Prize / Lottery / Reward Scam*, *Job / Loan / Money Scam*, or *Promotional / Marketing Spam*.
- **CSV / TXT Bulk Upload & Export:** Upload `.csv` or `.txt` files in the web dashboard and download a classified `.csv` scan report.
- **Active Learning & Live Retraining:** Flag wrong predictions (`Mark as Spam` / `Mark as Safe`) to save corrections into `data/user_feedback.tsv` and retrain the live model with one click.
- **Sender Allowlist / Blocklist & Persistent History:** Manage trusted senders and blocked keywords/domains across both Web and Android.
- **Offline Android App (`android-app/`):** Material 3 dark UI bundling `spam_classifier.ser` in `assets/` with **Share-to-Scan (`ACTION_SEND`)** from WhatsApp/Messages/Gmail and optional **Auto SMS Shield** (`BroadcastReceiver`).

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
| **Multinomial Naive Bayes (`alpha=0.1`)** 🏆 | **99.19%** | **99.30%** | **94.63%** | **96.91%** | **1** | **8** |
| Multinomial Naive Bayes (`alpha=0.5`) | 98.92% | 100.00% | 91.95% | 95.81% | 0 | 19 |
| Multinomial Naive Bayes (`alpha=1.0`) | 98.29% | 100.00% | 87.25% | 93.19% | 0 | 22 |
| Complement Naive Bayes (`alpha=0.5`) | 98.47% | 93.42% | 95.30% | 94.35% | 10 | 7 |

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
| `GET` | `/health` | Service, model readiness, and feedback count check |
| `GET` | `/api/metrics` | Accuracy, precision, recall, F1, confusion matrix & top keywords |
| `POST` | `/predict` | Classify a single message (`{"message": "...", "sender": "..."}`) |
| `POST` | `/predict-batch` | Classify multiple messages (`{"messages": ["...", "..."]}` or newline text) |
| `POST` | `/api/feedback` | Save a user correction (`{"message": "...", "is_spam": true\|false}`) |
| `POST` | `/api/retrain` | Retrain the model live including `data/user_feedback.tsv` |
| `GET` / `POST` | `/api/rules` | View, add, or remove Allowlist / Blocklist rules |
| `GET` / `DELETE` | `/api/history` | Fetch or clear persistent scan history |

---

## 🙌 Acknowledgements

- Inspired by [iamnitishpattar/SMS-spam-classifier](https://github.com/iamnitishpattar/SMS-spam-classifier)
- Trained on the [UCI SMS Spam Collection Dataset](https://archive.ics.uci.edu/ml/datasets/SMS+Spam+Collection)
