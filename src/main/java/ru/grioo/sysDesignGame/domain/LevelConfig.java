package ru.grioo.sysDesignGame.domain;

public record LevelConfig(
        String name,
        long durationUs,
        double rps,
        double readRatio,
        long bucketSizeUs,
        long seed
) {
    public LevelConfig {
        if (durationUs <= 0) {
            throw new IllegalArgumentException("durationUs must be greater than 0");
        }
        if (!(rps > 0) || Double.isInfinite(rps)) {
            throw new IllegalArgumentException("rps must be a finite number greater than 0");
        }
        if (!(readRatio >= 0.0 && readRatio <= 1.0)) {
            throw new IllegalArgumentException("readRatio must be in [0.0, 1.0]");
        }
        if (bucketSizeUs <= 0) {
            throw new IllegalArgumentException("bucketSizeUs must be greater than 0");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
    }
}