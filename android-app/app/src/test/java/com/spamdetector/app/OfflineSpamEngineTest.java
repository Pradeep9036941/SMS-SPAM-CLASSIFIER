package com.spamdetector.app;

import org.junit.Test;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OfflineSpamEngineTest {

    @Test
    public void loadsBundledModelAndClassifiesMessages() throws Exception {
        Path assetPath = Path.of("src/main/assets/spam_classifier.ser");
        assertTrue("Expected bundled model asset", Files.exists(assetPath));

        try (InputStream is = new FileInputStream(assetPath.toFile())) {
            OfflineSpamEngine engine = OfflineSpamEngine.fromStream(is);

            OfflineSpamEngine.PredictionResult spam =
                engine.predict("URGENT! You have WON a FREE $1,000 prize. Claim now!");
            assertTrue(spam.isSpam);
            assertTrue(spam.spamProbability > 80.0);
            assertEquals("Prize / Lottery / Reward Scam", spam.category);

            OfflineSpamEngine.PredictionResult phishing =
                engine.predict("Your bank KYC is suspended. Verify at http://bit.ly/kyc-login");
            assertTrue(phishing.isSpam);
            assertFalse(phishing.urlFindings.isEmpty());

            OfflineSpamEngine.PredictionResult ham =
                engine.predict("Hey, see you at 6 PM near the coffee shop.");
            assertFalse(ham.isSpam);
            assertTrue(ham.hamProbability > 80.0);
            assertEquals("Safe Conversation", ham.category);
        }
    }
}
