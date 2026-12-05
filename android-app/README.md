# AI Spam Detector — Android App (Java)

Offline Android SMS Spam Detection app powered by the exact same pure-Java TF-IDF + Naive Bayes model trained in the root project (`models/spam_classifier.ser`).

## Features

- **100% Offline AI Inference (`OfflineSpamEngine.java`)**: Loads `app/src/main/assets/spam_classifier.ser` directly on the device with zero network dependency.
- **Interactive Material 3 Dark UI (`MainActivity.java`, `activity_main.xml`)**:
  - One-click sample chips (`Spam Prize`, `Phishing Alert`, `Safe Text`)
  - Spam vs. Safe probability bars, confidence score, and Risk Level (`High` / `Medium` / `Low`)
  - Key Signal Tokens explaining why a message was flagged
  - Recent checks history
- **Auto SMS Shield (`SmsReceiver.java`, `SpamAlertNotifier.java`)**:
  - Optional toggle requesting `RECEIVE_SMS` and `POST_NOTIFICATIONS` permissions at runtime
  - Scans incoming SMS messages offline and shows a local high-priority notification when spam is detected

## How to Build the APK

1. Install **Android Studio** (or the Android SDK + Gradle).
2. Open the `android-app/` folder in **Android Studio** and let Gradle sync.
3. Click **Run** (on a phone or Android Emulator) or **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

Or from the command line once `ANDROID_HOME` and Gradle are configured:

```powershell
cd android-app
gradle assembleDebug
```

The debug APK will be generated at `android-app/app/build/outputs/apk/debug/app-debug.apk`.
