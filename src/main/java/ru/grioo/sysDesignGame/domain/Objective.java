package ru.grioo.sysDesignGame.domain;

/**
 * Цель сценария (SLO), с которой сравнивается результат симуляции.
 *
 * @param maxP95LatencyMs допустимый p95 времени ответа в миллисекундах, должен быть > 0
 * @param maxDropRate допустимая доля потерянных запросов в диапазоне [0.0, 1.0]
 */
public record Objective(double maxP95LatencyMs, double maxDropRate) {

    public Objective {
        if (!(maxP95LatencyMs > 0) || Double.isInfinite(maxP95LatencyMs)) {
            throw new IllegalArgumentException("maxP95LatencyMs must be a finite number greater than 0");
        }
        if (!(maxDropRate >= 0.0 && maxDropRate <= 1.0)) {
            throw new IllegalArgumentException("maxDropRate must be in [0.0, 1.0]");
        }
    }
}
