package ru.grioo.sysDesignGame.domain;

import java.util.List;

public record SimulationResult(
        long totalRequests,
        long completedRequests,
        long droppedRequests,
        double p50LatencyMs,
        double p95LatencyMs,
        double p99LatencyMs,
        List<TimeBucket> timeline
) {
    public SimulationResult {
        timeline = List.copyOf(timeline);
    }
}
