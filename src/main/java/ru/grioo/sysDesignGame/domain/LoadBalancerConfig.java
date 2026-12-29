package ru.grioo.sysDesignGame.domain;

import java.util.Random;

/**
 * Конфигурация балансировщика нагрузки.
 *
 * <p>Балансировщик сам почти не обрабатывает запросы: он тратит {@code processingTimeUs}
 * (можно 0) и маршрутизирует дальше. Если из его порта OUT выходит несколько рёбер,
 * движок распределяет запросы между целями по кругу (round-robin).
 *
 * <p>Типичное применение — несколько реплик БД: {@code app -> (READ) -> lb -> (OUT) -> db1, db2}.
 */
public record LoadBalancerConfig(
        String id,
        int maxConcurrency,
        int maxQueueSize,
        long processingTimeUs
) implements NodeConfig {

    public LoadBalancerConfig {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be null or blank");
        }
        if (maxConcurrency <= 0) {
            throw new IllegalArgumentException("maxConcurrency must be > 0");
        }
        if (maxQueueSize < 0) {
            throw new IllegalArgumentException("maxQueueSize must be >= 0");
        }
        if (processingTimeUs < 0) {
            throw new IllegalArgumentException("processingTimeUs must be >= 0");
        }
    }

    @Override
    public NodeOutcome decide(SimRequest request, Random random) {
        // Порт не задаём: движок выберет OUT и применит round-robin среди целей этого порта.
        return NodeOutcome.of(processingTimeUs);
    }
}
