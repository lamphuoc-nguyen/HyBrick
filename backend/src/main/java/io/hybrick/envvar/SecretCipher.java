package io.hybrick.envvar;

import io.hybrick.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Encrypts secret environment variable values with AES-256-GCM.
 *
 * <p>Ciphertext layout is {@code base64(iv || ciphertext || tag)} where the IV is a fresh random
 * 12-byte value generated per encryption. GCM is authenticated, so tampering with stored
 * ciphertext is detected on decryption rather than silently producing garbage plaintext.
 */
@Component
public class SecretCipher {

    private static final Logger log = LoggerFactory.getLogger(SecretCipher.class);

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final String KEY_ALGORITHM = "AES";

    private final SecureRandom random = new SecureRandom();
    private final SecretKey masterKey;

    public SecretCipher(SecretKey masterKey) {
        this.masterKey = masterKey;
    }

    /**
     * Builds the master key from a base64 encoded 32-byte secret.
     *
     * @param base64Key base64 encoded key material
     * @return an AES-256 secret key
     */
    public static SecretKey masterKeyFromBase64(String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            throw ApiException.badRequest("HYBRICK_MASTER_KEY is required but was not configured");
        }
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("HYBRICK_MASTER_KEY must be valid base64");
        }
        if (keyBytes.length != 32) {
            throw ApiException.badRequest(
                    "HYBRICK_MASTER_KEY must decode to exactly 32 bytes for AES-256, got " + keyBytes.length);
        }
        return new SecretKeySpec(keyBytes, KEY_ALGORITHM);
    }

    /**
     * Encrypts a plaintext value.
     *
     * @param plaintext value to protect
     * @return base64 encoded {@code iv || ciphertext || tag}
     */
    public String encrypt(String plaintext) {
        if (plaintext == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            byte[] envelope = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, envelope, 0, iv.length);
            System.arraycopy(ciphertext, 0, envelope, iv.length, ciphertext.length);
            return Base64.getEncoder().encodeToString(envelope);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to encrypt secret value", ex);
        }
    }

    /**
     * Decrypts a value produced by {@link #encrypt(String)}.
     *
     * @param ciphertext base64 encoded envelope
     * @return the original plaintext
     */
    public String decrypt(String ciphertext) {
        if (ciphertext == null) {
            return null;
        }
        try {
            byte[] envelope = Base64.getDecoder().decode(ciphertext);
            if (envelope.length <= IV_LENGTH) {
                throw ApiException.badRequest("Stored secret is malformed");
            }
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(envelope, 0, iv, 0, IV_LENGTH);
            byte[] ciphertextBytes = new byte[envelope.length - IV_LENGTH];
            System.arraycopy(envelope, IV_LENGTH, ciphertextBytes, 0, ciphertextBytes.length);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return new String(cipher.doFinal(ciphertextBytes), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException ex) {
            log.warn("Failed to decrypt secret value; the master key may have changed");
            throw new IllegalStateException("Unable to decrypt secret value", ex);
        }
    }
}
