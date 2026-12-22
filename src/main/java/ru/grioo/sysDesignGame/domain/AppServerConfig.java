package ru.grioo.sysDesignGame.domain;

public record AppServerConfig(
        String id,
        int maxConcurrency,
        int maxQueueSize,
        long baseProcessingTimeUs
) implements NodeConfig {
    @Override
    public long processingTimeUs(RequestType type) {
        return baseProcessingTimeUs;
    }


    public AppServerConfig {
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