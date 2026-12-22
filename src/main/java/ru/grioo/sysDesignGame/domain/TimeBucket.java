package ru.grioo.sysDesignGame.domain;

public record TimeBucket(
        long startUs,
        long endUs,
        long completed,
        long dropped,
        double avgLatencyMs,
        int maxQueueDepth
) {
}
