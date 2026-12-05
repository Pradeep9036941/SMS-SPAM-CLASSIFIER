package com.spamdetector.app;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Main screen for the offline AI SMS Spam Detector Android app.
 */
public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_PREFILL_MESSAGE = "extra_prefill_message";

    private OfflineSpamEngine spamEngine;
    private AndroidRuleAndHistoryStore store;

    private TextView modelSubtitle;
    private EditText senderInput;
    private EditText messageInput;
    private Button analyzeButton;
    private Button clearButton;
    private LinearLayout resultCard;
    private TextView resultBadge;
    private TextView categoryBadge;
    private TextView riskBadge;
    private TextView ruleOverrideText;
    private TextView spamProbText;
    private TextView hamProbText;
    private ProgressBar spamProgress;
    private ProgressBar hamProgress;
    private LinearLayout urlAlertCard;
    private TextView urlFindingsText;
    private ChipGroup signalsChipGroup;
    private EditText ruleInput;
    private ChipGroup rulesChipGroup;
    private LinearLayout historyContainer;
    private MaterialSwitch autoShieldSwitch;

    private final ActivityResultLauncher<String[]> smsPermissionLauncher =
        registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
            boolean smsGranted = Boolean.TRUE.equals(result.get(Manifest.permission.RECEIVE_SMS));
            setAutoShieldEnabled(smsGranted);
            autoShieldSwitch.setChecked(smsGranted);
            if (!smsGranted) {
                Toast.makeText(this, R.string.sms_permission_denied, Toast.LENGTH_LONG).show();
            } else {
                SpamAlertNotifier.ensureChannel(this);
                Toast.makeText(this, R.string.auto_shield_enabled_toast, Toast.LENGTH_SHORT).show();
            }
        });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new AndroidRuleAndHistoryStore(this);
        bindViews();
        initEngine();
        setupSampleChips();
        setupAutoShieldSwitch();
        setupButtons();
        renderRules();
        renderHistory();
        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncomingIntent(intent);
    }

    private void bindViews() {
        modelSubtitle = findViewById(R.id.modelSubtitle);
        senderInput = findViewById(R.id.senderInput);
        messageInput = findViewById(R.id.messageInput);
        analyzeButton = findViewById(R.id.analyzeButton);
        clearButton = findViewById(R.id.clearButton);
        resultCard = findViewById(R.id.resultCard);
        resultBadge = findViewById(R.id.resultBadge);
        categoryBadge = findViewById(R.id.categoryBadge);
        riskBadge = findViewById(R.id.riskBadge);
        ruleOverrideText = findViewById(R.id.ruleOverrideText);
        spamProbText = findViewById(R.id.spamProbText);
        hamProbText = findViewById(R.id.hamProbText);
        spamProgress = findViewById(R.id.spamProgress);
        hamProgress = findViewById(R.id.hamProgress);
        urlAlertCard = findViewById(R.id.urlAlertCard);
        urlFindingsText = findViewById(R.id.urlFindingsText);
        signalsChipGroup = findViewById(R.id.signalsChipGroup);
        ruleInput = findViewById(R.id.ruleInput);
        rulesChipGroup = findViewById(R.id.rulesChipGroup);
        historyContainer = findViewById(R.id.historyContainer);
        autoShieldSwitch = findViewById(R.id.autoShieldSwitch);
    }

    private void initEngine() {
        try {
            spamEngine = OfflineSpamEngine.fromAssets(this);
            modelSubtitle.setText(String.format(
                Locale.US,
                "Offline AI • %s (%d terms)",
                spamEngine.getModelName(),
                spamEngine.getVocabularySize()
            ));
        } catch (Exception e) {
            analyzeButton.setEnabled(false);
            modelSubtitle.setText(R.string.model_load_error);
        }
    }

    private void setupSampleChips() {
        findViewById(R.id.chipSpamPrize).setOnClickListener(v ->
            prefillAndAnalyze("URGENT! You have won a FREE $1,000 gift card. Reply CLAIM now or call 0800-555-0199!")
        );
        findViewById(R.id.chipPhishing).setOnClickListener(v ->
            prefillAndAnalyze("Your bank KYC is suspended. Verify immediately at http://bit.ly/verify-kyc-now")
        );
        findViewById(R.id.chipSafeText).setOnClickListener(v ->
            prefillAndAnalyze("Hey, are we still meeting at 6 PM near the coffee shop? Let me know if you are late.")
        );
    }

    private void setupAutoShieldSwitch() {
        SharedPreferences prefs = getSharedPreferences(SmsReceiver.PREFS_NAME, MODE_PRIVATE);
        boolean enabled = prefs.getBoolean(SmsReceiver.KEY_AUTO_SHIELD, false) && hasSmsPermission();
        autoShieldSwitch.setChecked(enabled);

        autoShieldSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) {
                return;
            }
            if (isChecked) {
                requestShieldPermissions();
            } else {
                setAutoShieldEnabled(false);
                Toast.makeText(this, R.string.auto_shield_disabled_toast, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setupButtons() {
        analyzeButton.setOnClickListener(v -> analyzeCurrentInput());
        clearButton.setOnClickListener(v -> {
            senderInput.setText("");
            messageInput.setText("");
            resultCard.setVisibility(View.GONE);
        });

        findViewById(R.id.btnTrustRule).setOnClickListener(v -> {
            String value = ruleInput.getText().toString().trim();
            if (!value.isEmpty()) {
                store.addRule(false, value);
                ruleInput.setText("");
                renderRules();
            }
        });

        findViewById(R.id.btnBlockRule).setOnClickListener(v -> {
            String value = ruleInput.getText().toString().trim();
            if (!value.isEmpty()) {
                store.addRule(true, value);
                ruleInput.setText("");
                renderRules();
            }
        });

        findViewById(R.id.clearHistoryButton).setOnClickListener(v -> {
            store.clearHistory();
            renderHistory();
        });
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        if (Intent.ACTION_SEND.equals(intent.getAction()) && "text/plain".equals(intent.getType())) {
            String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (sharedText != null && !sharedText.isBlank()) {
                prefillAndAnalyze(sharedText);
                return;
            }
        }
        if (intent.hasExtra(EXTRA_PREFILL_MESSAGE)) {
            String msg = intent.getStringExtra(EXTRA_PREFILL_MESSAGE);
            if (msg != null && !msg.isBlank()) {
                prefillAndAnalyze(msg);
            }
        }
    }

    private void prefillAndAnalyze(String sample) {
        messageInput.setText(sample);
        analyzeCurrentInput();
    }

    private void analyzeCurrentInput() {
        if (spamEngine == null) {
            return;
        }
        String text = messageInput.getText().toString().trim();
        String sender = senderInput.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, R.string.empty_message_hint, Toast.LENGTH_SHORT).show();
            return;
        }

        OfflineSpamEngine.PredictionResult result = spamEngine.predict(text, sender, store);
        store.addHistory(result, sender);
        renderResult(result);
        renderHistory();
    }

    private void renderResult(OfflineSpamEngine.PredictionResult result) {
        resultCard.setVisibility(View.VISIBLE);

        if (result.isSpam) {
            resultBadge.setText(R.string.verdict_spam);
            resultBadge.setBackgroundResource(R.drawable.bg_badge_spam);
            resultBadge.setTextColor(ContextCompat.getColor(this, R.color.spam_text));
        } else {
            resultBadge.setText(R.string.verdict_safe);
            resultBadge.setBackgroundResource(R.drawable.bg_badge_ham);
            resultBadge.setTextColor(ContextCompat.getColor(this, R.color.ham_text));
        }

        categoryBadge.setText(result.category);
        riskBadge.setText(String.format(
            Locale.US,
            "Risk: %s (%s)",
            result.riskLevel,
            result.formattedConfidence()
        ));

        if (result.ruleOverride != null) {
            ruleOverrideText.setVisibility(View.VISIBLE);
            ruleOverrideText.setText("Applied Rule: " + result.ruleOverride);
        } else {
            ruleOverrideText.setVisibility(View.GONE);
        }

        spamProbText.setText(String.format(Locale.US, "%.2f%%", result.spamProbability));
        hamProbText.setText(String.format(Locale.US, "%.2f%%", result.hamProbability));
        spamProgress.setProgress((int) Math.round(result.spamProbability));
        hamProgress.setProgress((int) Math.round(result.hamProbability));

        if (!result.urlFindings.isEmpty()) {
            urlAlertCard.setVisibility(View.VISIBLE);
            StringBuilder sb = new StringBuilder();
            for (String finding : result.urlFindings) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("• ").append(finding);
            }
            urlFindingsText.setText(sb.toString());
        } else {
            urlAlertCard.setVisibility(View.GONE);
        }

        signalsChipGroup.removeAllViews();
        for (OfflineSpamEngine.SignalToken token : result.topSignals) {
            Chip chip = new Chip(this);
            chip.setText(token.term + (token.leansSpam ? " (spam)" : " (safe)"));
            chip.setClickable(false);
            chip.setCheckable(false);
            chip.setChipBackgroundColorResource(
                token.leansSpam ? R.color.spam_chip_bg : R.color.ham_chip_bg
            );
            chip.setTextColor(ContextCompat.getColor(
                this,
                token.leansSpam ? R.color.spam_text : R.color.ham_text
            ));
            signalsChipGroup.addView(chip);
        }
    }

    private void renderRules() {
        rulesChipGroup.removeAllViews();
        for (String allowed : store.getAllowlist()) {
            Chip chip = new Chip(this);
            chip.setText("Trust: " + allowed);
            chip.setCloseIconVisible(true);
            chip.setChipBackgroundColorResource(R.color.ham_chip_bg);
            chip.setTextColor(ContextCompat.getColor(this, R.color.ham_text));
            chip.setOnCloseIconClickListener(v -> {
                store.removeRule(false, allowed);
                renderRules();
            });
            rulesChipGroup.addView(chip);
        }
        for (String blocked : store.getBlocklist()) {
            Chip chip = new Chip(this);
            chip.setText("Block: " + blocked);
            chip.setCloseIconVisible(true);
            chip.setChipBackgroundColorResource(R.color.spam_chip_bg);
            chip.setTextColor(ContextCompat.getColor(this, R.color.spam_text));
            chip.setOnCloseIconClickListener(v -> {
                store.removeRule(true, blocked);
                renderRules();
            });
            rulesChipGroup.addView(chip);
        }
    }

    private void renderHistory() {
        historyContainer.removeAllViews();
        List<AndroidRuleAndHistoryStore.HistoryEntry> entries = store.getHistory();
        for (AndroidRuleAndHistoryStore.HistoryEntry item : entries) {
            TextView row = new TextView(this);
            row.setPadding(24, 18, 24, 18);
            row.setBackgroundResource(R.drawable.bg_input);
            row.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            String preview = item.message.length() > 55
                ? item.message.substring(0, 55) + "..."
                : item.message;
            String senderTag = item.sender.isEmpty() ? "" : "(" + item.sender + ") ";
            row.setText(String.format(
                Locale.US,
                "[%s • %s] %s%s",
                item.label.toUpperCase(Locale.US),
                item.confidence,
                senderTag,
                preview
            ));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.bottomMargin = 14;
            row.setLayoutParams(params);
            historyContainer.addView(row);
        }
    }

    private boolean hasSmsPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS)
            == PackageManager.PERMISSION_GRANTED;
    }

    private void requestShieldPermissions() {
        List<String> toRequest = new ArrayList<>();
        if (!hasSmsPermission()) {
            toRequest.add(Manifest.permission.RECEIVE_SMS);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
            toRequest.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (toRequest.isEmpty()) {
            setAutoShieldEnabled(true);
            SpamAlertNotifier.ensureChannel(this);
            Toast.makeText(this, R.string.auto_shield_enabled_toast, Toast.LENGTH_SHORT).show();
        } else {
            smsPermissionLauncher.launch(toRequest.toArray(new String[0]));
        }
    }

    private void setAutoShieldEnabled(boolean enabled) {
        getSharedPreferences(SmsReceiver.PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putBoolean(SmsReceiver.KEY_AUTO_SHIELD, enabled)
            .apply();
    }
}
