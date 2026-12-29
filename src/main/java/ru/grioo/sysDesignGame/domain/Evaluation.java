package ru.grioo.sysDesignGame.domain;

import java.util.List;

/**
 * Оценка результата симуляции относительно цели сценария.
 *
 * @param passed уложился ли результат в бюджет по задержке и потерям
 * @param p95LatencyMs фактический p95 в миллисекундах
 * @param dropRate фактическая доля потерь
 * @param failures человекочитаемые причины провала (пусто, если passed == true)
 */
public record Evaluation(
        boolean passed,
        double p95LatencyMs,
        double dropRate,
        List<String> failures
) {

    public Evaluation {
        failures = failures == null ? List.of() : List.copyOf(failures);
    }
}
