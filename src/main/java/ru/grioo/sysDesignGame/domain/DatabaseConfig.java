package ru.grioo.sysDesignGame.domain;

import java.util.Random;

/**
 * Конфигурация базы данных: пул воркеров, ограниченная очередь, базовая задержка и индекс.
 *
 * <p>Индекс — классический trade-off: READ обрабатывается вдвое быстрее, а WRITE дороже
 * примерно на 30%, потому что индекс приходится обновлять.
 */
public record DatabaseConfig(
        String id,
        int maxConcurrency,
        int maxQueueSize,
        long baseProcessingTimeUs,
        boolean indexed
) implements NodeConfig {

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

    /**
     * Время обработки запроса с учётом индекса.
     *
     * <p>Без индекса — базовая задержка. С индексом: READ делится на 2 (не меньше 1 мкс),
     * WRITE умножается на 1.3 с округлением и гарантированно не меньше base + 1 мкс,
     * чтобы штраф на запись не исчезал из-за округления при малых значениях.
     */
    public long processingTimeUs(RequestType type) {
        if (!indexed) {
            return baseProcessingTimeUs;
        }
        return type == RequestType.READ
                ? Math.max(1L, baseProcessingTimeUs / 2)
                : Math.max(baseProcessingTimeUs + 1, Math.round(baseProcessingTimeUs * 1.3));
    }

    @Override
    public NodeOutcome decide(SimRequest request, Random random) {
        return NodeOutcome.of(processingTimeUs(request.type()));
    }
}
