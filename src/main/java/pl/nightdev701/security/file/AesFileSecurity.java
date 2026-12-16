package pl.nightdev701.security.file;

import pl.nightdev701.logger.AbstractLogger;
import pl.nightdev701.util.crypto.FileCryptoForm;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.logging.Level;

public class AesFileSecurity implements FileCryptoForm {

    private static final byte[] GCM_HEADER = "OAPI-GCM1".getBytes(StandardCharsets.UTF_8);
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final int IV_LENGTH_BYTES = 12;
    private final String encryptionKey;
    private final AbstractLogger logger;

    public AesFileSecurity(String encryptionKey, AbstractLogger logger) {
        this.encryptionKey = encryptionKey;
        this.logger = logger;
    }

    @Override
    public void encrypt(String inputFile, String outputFile) throws Exception {
        SecretKeySpec secretKey = deriveKey();
        byte[] iv = new byte[IV_LENGTH_BYTES];
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
        try (OutputStream outputStream = new FileOutputStream(outputFile);
             OutputStream headerOutput = outputStream) {
            headerOutput.write(GCM_HEADER);
            headerOutput.write(iv);
            try (CipherOutputStream cipherOutputStream =
                         new CipherOutputStream(headerOutput, cipher);
                 InputStream inputStream = new FileInputStream(inputFile)) {
                inputStream.transferTo(cipherOutputStream);
            }
        }

        var del = new File(inputFile).delete();

        if (del) {
            logger.log(Level.INFO, "File encrypted");
        }
    }

    @Override
    public void decrypt(String inputFile, String outputFile) throws Exception {
        SecretKeySpec secretKey = deriveKey();
        try (InputStream inputStream = new FileInputStream(inputFile)) {
            byte[] header = inputStream.readNBytes(GCM_HEADER.length);
            if (header.length == GCM_HEADER.length
                    && java.util.Arrays.equals(header, GCM_HEADER)) {
                byte[] iv = inputStream.readNBytes(IV_LENGTH_BYTES);
                if (iv.length != IV_LENGTH_BYTES) {
                    throw new IllegalArgumentException("Encrypted file is missing its IV.");
                }
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, secretKey,
                        new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
                try (CipherInputStream cipherInputStream = new CipherInputStream(inputStream, cipher);
                     OutputStream outputStream = new FileOutputStream(outputFile)) {
                    cipherInputStream.transferTo(outputStream);
                }
            } else {
                // Legacy ECB files have no header; read the input again for migration.
                Cipher legacyCipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
                SecretKeySpec legacyKey = new SecretKeySpec(
                        this.encryptionKey.getBytes(StandardCharsets.UTF_8), "AES");
                legacyCipher.init(Cipher.DECRYPT_MODE, legacyKey);
                try (CipherInputStream legacyInput =
                             new CipherInputStream(new java.io.SequenceInputStream(
                                     new java.io.ByteArrayInputStream(header),
                                     inputStream), legacyCipher);
                     OutputStream outputStream = new FileOutputStream(outputFile)) {
                    legacyInput.transferTo(outputStream);
                }
            }
        }

        var del = new File(inputFile).delete();

        if (del) {
            logger.log(Level.INFO, "File decrypted");
        }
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
