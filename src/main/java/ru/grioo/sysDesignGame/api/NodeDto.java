package ru.grioo.sysDesignGame.api;

/**
 * Описание узла топологии в JSON-запросе.
 *
 * <p>Один DTO на все типы узлов: поле {@code type} задаёт, какие остальные поля обязательны.
 * <ul>
 *   <li>{@code app} — maxConcurrency, maxQueueSize, baseProcessingTimeUs;</li>
 *   <li>{@code db} — maxConcurrency, maxQueueSize, baseProcessingTimeUs, indexed (необязательно);</li>
 *   <li>{@code cache} — maxConcurrency, maxQueueSize, hitRatio, hitProcessingTimeUs, missProcessingTimeUs;</li>
 *   <li>{@code lb} — maxConcurrency, maxQueueSize, baseProcessingTimeUs (необязательно, по умолчанию 0).</li>
 * </ul>
 */
public record NodeDto(
        String type,
        String id,
        Integer maxConcurrency,
        Integer maxQueueSize,
        Long baseProcessingTimeUs,
        Boolean indexed,
        Double hitRatio,
        Long hitProcessingTimeUs,
        Long missProcessingTimeUs
) {
}
