package io.hybrick.tunnel;

/**
 * Lifecycle states of a tunnel.
 */
public enum TunnelStatus {

    /** The cloudflared process is starting and has not reported a URL yet. */
    STARTING,

    /** The tunnel is live and serving traffic. */
    ACTIVE,

    /** The tunnel was closed on request. */
    CLOSED,

    /** The tunnel ended because its TTL elapsed. */
    EXPIRED,

    /** The tunnel could not be established. */
    FAILED
}
