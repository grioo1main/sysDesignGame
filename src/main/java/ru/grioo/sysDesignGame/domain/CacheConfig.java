package ru.grioo.sysDesignGame.domain;

import java.util.Random;

/**
 * Конфигурация кэша перед базой данных.
 *
 * <p>Кэш — узел с вероятностным исходом: на каждый запрос бросается монета с вероятностью
 * {@code hitRatio}. Попадание обслуживается за {@code hitProcessingTimeUs} и завершает запрос
 * на кэше ({@link NodeOutcome#terminal(long)}): ответ возвращается клиенту без похода в БД.
 * Промах обслуживается за {@code missProcessingTimeUs} и уходит в порт {@link #MISS_PORT},
 * откуда обычно ведёт ребро в БД. Отдельный порт для hit в топологии не нужен:
 * попадание — терминальный исход, запрос завершается прямо на кэше.
 *
 * <p>Бросок делается тем же {@link Random}, что и генерация трафика, поэтому прогон остаётся
 * воспроизводимым при одинаковом seed.
 */
public record CacheConfig(
        String id,
        int maxConcurrency,
        int maxQueueSize,
        double hitRatio,
        long hitProcessingTimeUs,
        long missProcessingTimeUs
) implements NodeConfig {

    /** Порт, в который уходит запрос при промахе кэша (обычно ведёт в БД). */
    public static final String MISS_PORT = "MISS";

    public CacheConfig {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be null or blank");
        }
        if (maxConcurrency <= 0) {
            throw new IllegalArgumentException("maxConcurrency must be > 0");
        }
        if (maxQueueSize < 0) {
            throw new IllegalArgumentException("maxQueueSize must be >= 0");
        }
        if (!(hitRatio >= 0.0 && hitRatio <= 1.0)) {
            throw new IllegalArgumentException("hitRatio must be in [0.0, 1.0]");
        }
        if (hitProcessingTimeUs <= 0) {
            throw new IllegalArgumentException("hitProcessingTimeUs must be > 0");
        }
        if (missProcessingTimeUs <= 0) {
            throw new IllegalArgumentException("missProcessingTimeUs must be > 0");
        }
    }

    @Override
    public NodeOutcome decide(SimRequest request, Random random) {
        boolean hit = random.nextDouble() < hitRatio;
        return hit
                ? NodeOutcome.terminal(hitProcessingTimeUs)
                : NodeOutcome.toPort(missProcessingTimeUs, MISS_PORT);
    }
}
