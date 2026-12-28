package io.hybrick.envvar.config;

import io.hybrick.common.config.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM symmetric cipher for encrypting secret environment variables at rest.
 *
 * <p>Every encryption uses a fresh, random 96-bit IV so that identical plaintexts never produce
 * identical ciphertexts. The IV is prepended to the ciphertext and the whole thing is Base64-encoded
 * for storage. GCM provides authenticity: any tampering with the stored bytes causes decryption to
 * fail, which is reported as {@link IllegalStateException}.
 */
public class SecretCipher {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String UTF_8 = StandardCharsets.UTF_8.name();

    private final SecretKey key;

    /**
     * Creates a cipher bound to the given 256-bit AES key.
     *
     * @param key must be a 256-bit AES key
     */
    public SecretCipher(SecretKey key) {
        if (key.getEncoded() == null || key.getEncoded().length != 32) {
            throw new ApiException("Master key must be exactly 32 bytes (256 bits)");
        }
        this.key = key;
    }

    /**
     * Parses a Base64-encoded master key into an AES {@link SecretKey}.
     *
     * @param base64Key the Base64 key material; must decode to exactly 32 bytes
     * @throws ApiException when the input is blank or does not decode to 32 bytes
     */
    public static SecretKey masterKeyFromBase64(String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            throw new ApiException("Master key is required");
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(base64Key);
        } catch (IllegalArgumentException e) {
            throw new ApiException("Master key is not valid Base64", e);
        }
        if (decoded.length != 32) {
            throw new ApiException("Master key must be exactly 32 bytes (256 bits)");
        }
        return new SecretKeySpec(decoded, "AES");
    }

    /**
     * Encrypts a plaintext value with a fresh random IV.
     *
     * @param plaintext the value to encrypt, may be empty
     * @return Base64-encoded IV concatenated with the GCM ciphertext (which includes the auth tag)
     * @throws IllegalStateException if the underlying crypto provider fails
     */
    public String encrypt(String plaintext) {
        byte[] input = plaintext.getBytes(StandardCharsets.UTF_8);
        byte[] iv = new byte[IV_BYTES];
        java.security.SecureRandom random = new java.security.SecureRandom();
        random.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(input);
            byte[] combined = new byte[IV_BYTES + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, IV_BYTES);
            System.arraycopy(ciphertext, 0, combined, IV_BYTES, ciphertext.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    /**
     * Decrypts a value previously produced by {@link #encrypt(String)}.
     *
     * @param ciphertext Base64-encoded IV + ciphertext as produced by {@link #encrypt}
     * @return the original plaintext
     * @throws IllegalStateException if the ciphertext is malformed or has been tampered with
     */
    public String decrypt(String ciphertext) {
        if (ciphertext == null || ciphertext.isEmpty()) {
            return "";
        }
        byte[] combined;
        try {
            combined = Base64.getDecoder().decode(ciphertext);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Ciphertext is not valid Base64", e);
        }
        if (combined.length < IV_BYTES + 1) {
            throw new IllegalStateException("Ciphertext is too short");
        }
        byte[] iv = new byte[IV_BYTES];
        byte[] payload = new byte[combined.length - IV_BYTES];
        System.arraycopy(combined, 0, iv, 0, IV_BYTES);
        System.arraycopy(combined, IV_BYTES, payload, 0, payload.length);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] plaintext = cipher.doFinal(payload);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Decryption failed: ciphertext may be tampered", e);
        }
    }
}
