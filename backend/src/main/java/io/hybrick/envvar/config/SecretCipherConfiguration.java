package io.hybrick.envvar.config;

import io.hybrick.common.config.ApiException;
import io.hybrick.envvar.config.SecretCipher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import javax.crypto.SecretKey;

/**
 * Configuration for secret environment variable encryption.
 *
 * <p>Creates the {@link SecretCipher} bean from the Base64-encoded 256-bit master key supplied via
 * {@code hybrick.master-key}. The key encrypts all stored secret values with AES-256-GCM and cannot
 * be recovered if lost.
 */
@Configuration
public class SecretCipherConfiguration {

    /**
     * Creates the application-wide cipher from the configured master key.
     *
     * @param masterKeyBase64 Base64-encoded 32-byte AES-256 key
     * @throws ApiException when the key is blank or does not decode to 32 bytes
     */
    @Bean
    public SecretCipher secretCipher(@Value("${hybrick.master-key:}") String masterKeyBase64) {
        if (masterKeyBase64 == null || masterKeyBase64.isBlank()) {
            throw new ApiException("hybrick.master-key is required to encrypt secret env vars");
        }
        return new SecretCipher(SecretCipher.masterKeyFromBase64(masterKeyBase64));
    }
}
