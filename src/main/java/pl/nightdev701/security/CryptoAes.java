package pl.nightdev701.security;

/*

Lukas - 21:45
25.08.2023
https://github.com/NightDev701

© SunLightScorpion 2020 - 2023

*/

import pl.nightdev701.logger.AbstractLogger;
import pl.nightdev701.util.crypto.CryptoForm;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.logging.Level;

public class CryptoAes implements CryptoForm {

    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final int IV_LENGTH_BYTES = 12;
    private final String encryptionKey;
    private final AbstractLogger logger;

    public CryptoAes(String encryptionKey, AbstractLogger logger) {
        this.encryptionKey = encryptionKey;
        this.logger = logger;
    }

    /**
     * encrypt data
     */
    @Override
    public String encrypt(String plainText) throws Exception {
        SecretKeySpec secretKey = deriveKey();
        byte[] iv = new byte[IV_LENGTH_BYTES];
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
        byte[] encryptedBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

        logger.log(Level.INFO, "String encrypted");

        return "v1:" + Base64.getEncoder().encodeToString(iv) + ":" + Base64.getEncoder().encodeToString(encryptedBytes);
    }

    /**
     * decrypt data
     */
    @Override
    public String decrypt(String encryptedText) throws Exception {
        if (!encryptedText.startsWith("v1:")) {
            SecretKeySpec legacyKey = new SecretKeySpec(
                    this.encryptionKey.getBytes(StandardCharsets.UTF_8), "AES");
            Cipher legacyCipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
            legacyCipher.init(Cipher.DECRYPT_MODE, legacyKey);
            byte[] decryptedBytes = legacyCipher.doFinal(Base64.getDecoder().decode(encryptedText));
            logger.log(Level.INFO, "Legacy string decrypted");
            return new String(decryptedBytes, StandardCharsets.UTF_8);
        }
        String[] parts = encryptedText.split(":", 3);
        if (parts.length != 3) {
            throw new IllegalArgumentException("Invalid encrypted value format.");
        }
        SecretKeySpec secretKey = deriveKey();
        byte[] iv = Base64.getDecoder().decode(parts[1]);
        byte[] encryptedBytes = Base64.getDecoder().decode(parts[2]);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
        byte[] decryptedBytes = cipher.doFinal(encryptedBytes);

        logger.log(Level.INFO, "String decrypted");

        return new String(decryptedBytes, StandardCharsets.UTF_8);
    }

    private SecretKeySpec deriveKey() throws Exception {
        if (encryptionKey == null || encryptionKey.isBlank()) {
            throw new IllegalArgumentException("Encryption key must not be blank.");
        }
        byte[] key = MessageDigest.getInstance("SHA-256")
                .digest(encryptionKey.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(key, "AES");
    }

}
