package io.hybrick.project;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Resource ceilings applied to a project's containers.
 *
 * <p>Memory is expressed in mebibytes and CPU in fractional cores so that limits can be fractional
 * (for example {@code 0.5} cores).
 */
@Embeddable
public class ResourceLimits {

    public static final long MIN_MEMORY_MB = 64L;
    public static final long MAX_MEMORY_MB = 8192L;
    public static final double MIN_CPU = 0.1D;
    public static final double MAX_CPU = 8.0D;

    @DecimalMin("0.1")
    @DecimalMax("8.0")
    @Column(name = "cpu_cores")
    private double cpuCores;

    @Min((int) MIN_MEMORY_MB)
    @Max((int) MAX_MEMORY_MB)
    @Column(name = "memory_limit_mb")
    private long memoryLimitMb;

    public ResourceLimits() {
    }

    public ResourceLimits(double cpuCores, long memoryLimitMb) {
        this.cpuCores = cpuCores;
        this.memoryLimitMb = memoryLimitMb;
    }

    public static ResourceLimits defaults() {
        return new ResourceLimits(1.0D, 512L);
    }

    public double getCpuCores() {
        return cpuCores;
    }

    public void setCpuCores(double cpuCores) {
        this.cpuCores = cpuCores;
    }

    public long getMemoryLimitMb() {
        return memoryLimitMb;
    }

    public void setMemoryLimitMb(long memoryLimitMb) {
        this.memoryLimitMb = memoryLimitMb;
    }

    /** Memory ceiling expressed in bytes, the unit the Docker Engine expects. */
    public long memoryLimitBytes() {
        return memoryLimitMb * 1024L * 1024L;
    }

    /** CPU ceiling expressed in nano CPUs, the unit the Docker Engine expects. */
    public long nanoCpus() {
        return Math.round(cpuCores * 1_000_000_000D);
    }
}
