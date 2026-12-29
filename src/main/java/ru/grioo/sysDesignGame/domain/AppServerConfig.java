package ru.grioo.sysDesignGame.domain;

import java.util.Random;

/**
 * Конфигурация сервера приложений: пул воркеров, ограниченная очередь и базовая задержка обработки.
 *
 * <p>Время обработки не зависит от типа запроса и от состояния системы: это «чистый» узел
 * без внутренних эффектов, на его фоне видно влияние других компонентов.
 */
public record AppServerConfig(
        String id,
        int maxConcurrency,
        int maxQueueSize,
        long baseProcessingTimeUs
) implements NodeConfig {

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

    /**
     * Время обработки запроса данного типа: для сервера приложений одинаково для READ и WRITE.
     */
    public long processingTimeUs(RequestType type) {
        return baseProcessingTimeUs;
    }

    @Override
    public NodeOutcome decide(SimRequest request, Random random) {
        return NodeOutcome.of(processingTimeUs(request.type()));
    }
}
