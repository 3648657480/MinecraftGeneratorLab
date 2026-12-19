package com.generatorlab.api;

/**
 * A GeneratorLab density generator.
 *
 * <p>Implementations receive absolute block coordinates and must be pure and
 * thread-safe: parallel world generation may call {@link #density(SamplePoint)}
 * from several workers at once. Positive values mean solid, non-positive values
 * mean air. The engine owns the surrounding terrain stages and interpolation.</p>
 */
public interface DensityGenerator {
    /**
     * Returns the density at one absolute block position.
     *
     * @param point absolute coordinates and the world seed
     * @return positive for solid, non-positive for air
     */
    float density(SamplePoint point);
}
