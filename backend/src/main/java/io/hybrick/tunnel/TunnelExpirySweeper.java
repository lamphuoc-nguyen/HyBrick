package io.hybrick.tunnel;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Closes tunnels whose TTL has elapsed.
 */
@Component
public class TunnelExpirySweeper {

    private final TunnelService tunnelService;

    public TunnelExpirySweeper(TunnelService tunnelService) {
        this.tunnelService = tunnelService;
    }

    @Scheduled(fixedDelayString = "${hybrick.tunnel.sweep-interval-ms:30000}")
    public void sweep() {
        int expired = tunnelService.expireElapsed();
        if (expired > 0) {
            org.slf4j.LoggerFactory.getLogger(TunnelExpirySweeper.class)
                    .info("Closed {} expired tunnel(s)", expired);
        }
    }
}
