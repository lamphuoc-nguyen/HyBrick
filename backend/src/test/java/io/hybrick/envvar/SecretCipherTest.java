package io.hybrick.envvar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.hybrick.common.config.ApiException;
import io.hybrick.envvar.config.SecretCipher;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SecretCipherTest {

    private SecretCipher cipher;

    @BeforeEach
    void setUp() {
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) i;
        }
        cipher = new SecretCipher(new javax.crypto.spec.SecretKeySpec(key, "AES"));
    }

    @Test
    void encryptsAndDecryptsRoundTrip() {
        String plaintext = "s3cr3t-value";

        String encrypted = cipher.encrypt(plaintext);

        assertThat(encrypted).isNotEqualTo(plaintext);
        assertThat(cipher.decrypt(encrypted)).isEqualTo(plaintext);
    }

    @Test
    void usesAFreshIvForEveryEncryption() {
        String plaintext = "same-value";

        String first = cipher.encrypt(plaintext);
        String second = cipher.encrypt(plaintext);

        assertThat(first).isNotEqualTo(second);
        assertThat(cipher.decrypt(first)).isEqualTo(cipher.decrypt(second));
    }

    @Test
    void handlesEmptyStrings() {
        assertThat(cipher.decrypt(cipher.encrypt(""))).isEmpty();
    }

    @Test
    void handlesUnicodeValues() {
        String plaintext = "mật khẩu-ẫ-🔐";

        assertThat(cipher.decrypt(cipher.encrypt(plaintext))).isEqualTo(plaintext);
    }

    @Test
    void rejectsTamperedCiphertext() {
        String encrypted = cipher.encrypt("original");
        byte[] raw = java.util.Base64.getDecoder().decode(encrypted);
        raw[raw.length - 1] ^= 0x01;
        String tampered = java.util.Base64.getEncoder().encodeToString(raw);

        assertThatThrownBy(() -> cipher.decrypt(tampered))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsKeysThatAreNot256Bit() {
        String shortKey = java.util.Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> SecretCipher.masterKeyFromBase64(shortKey))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void rejectsMissingKeys() {
        assertThatThrownBy(() -> SecretCipher.masterKeyFromBase64("  "))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("required");
    }

    @Test
    void acceptsAValidBase64Key() {
        SecretKey key = SecretCipher.masterKeyFromBase64(
                java.util.Base64.getEncoder().encodeToString(new byte[32]));

        assertThat(key.getAlgorithm()).isEqualTo("AES");
        assertThat(key.getEncoded()).hasSize(32);
    }
}
