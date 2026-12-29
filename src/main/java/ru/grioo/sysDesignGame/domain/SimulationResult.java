package ru.grioo.sysDesignGame.domain;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Итог одного прогона симуляции.
 *
 * <p>Инвариант: {@code totalRequests == completedRequests + droppedRequests}.
 * Персентили считаются только по завершённым запросам. {@code dropsByReason} всегда содержит
 * все причины из {@link DropReason} (с нулями для неиспользованных).
 */
public record SimulationResult(
        long totalRequests,
        long completedRequests,
        long droppedRequests,
        double p50LatencyMs,
        double p95LatencyMs,
        double p99LatencyMs,
        Map<DropReason, Long> dropsByReason,
        List<TimeBucket> timeline
) {

    public SimulationResult {
        timeline = timeline == null ? List.of() : List.copyOf(timeline);
        Map<DropReason, Long> copy = new EnumMap<>(DropReason.class);
        for (DropReason reason : DropReason.values()) {
            copy.put(reason, 0L);
        }
        if (dropsByReason != null) {
            copy.putAll(dropsByReason);
        }
        dropsByReason = Collections.unmodifiableMap(copy);
    }

    /** Доля потерянных запросов от общего числа; 0, если запросов не было. */
    public double dropRate() {
        return totalRequests == 0 ? 0.0 : (double) droppedRequests / totalRequests;
    }
}
