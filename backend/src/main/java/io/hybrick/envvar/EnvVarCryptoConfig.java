package io.hybrick.envvar;

import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the AES-256 master key used to protect secret environment variables.
 *
 * <p>The key material comes from {@code HYBRICK_MASTER_KEY} and must be base64 encoded. It is
 * never written to disk or returned by the API.
 */
@Configuration
public class EnvVarCryptoConfig {

    @Bean
    public SecretKey hybrickMasterKey(
            @Value("${hybrick.master-key:${HYBRICK_MASTER_KEY:}}") String configuredKey) {
        return SecretCipher.masterKeyFromBase64(configuredKey);
    }

    @Bean
    public SecretCipher secretCipher(SecretKey hybrickMasterKey) {
        return new SecretCipher(hybrickMasterKey);
    }
}
