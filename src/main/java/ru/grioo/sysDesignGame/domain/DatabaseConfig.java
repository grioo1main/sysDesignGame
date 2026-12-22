package ru.grioo.sysDesignGame.domain;

public record DatabaseConfig(
        String id,
        int maxConcurrency,
        int maxQueueSize,
        long baseProcessingTimeUs,
        boolean indexed
) implements NodeConfig {
    @Override
    public long processingTimeUs(RequestType type) {
        if (!indexed) {
            return baseProcessingTimeUs;
        }
        return type == RequestType.READ
                ? Math.max(1L, baseProcessingTimeUs / 2)
                : (long) (baseProcessingTimeUs * 1.3);
    }

    public DatabaseConfig {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be null or blank");
        }
        if (maxConcurrency <= 0) {
            throw new IllegalArgumentException("maxConcurrency must be > 0");
        }
        if (maxQueueSize < 0) {
            throw new IllegalArgumentException("maxQueueSize must be >= 0");
        }
        if (baseProcessingTimeUs <= 0) {
            throw new IllegalArgumentException("baseProcessingTimeUs must be > 0");
        }
    }
}