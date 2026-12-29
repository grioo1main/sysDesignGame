package ru.grioo.sysDesignGame.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Сравнивает результат симуляции с целью сценария.
 *
 * <p>Правила простые и намеренно жёсткие: пройдено, только если p95 не превышает бюджет
 * и доля потерь не превышает допустимую. Любое нарушение добавляется в список причин,
 * чтобы игрок понимал, что именно сломалось.
 */
public final class ScenarioEvaluator {

    private ScenarioEvaluator() {
    }

    /**
     * Оценивает результат относительно цели.
     *
     * @param result результат прогона
     * @param objective бюджет по задержке и потерям
     * @return оценка с флагом прохождения и причинами провала
     */
    public static Evaluation evaluate(SimulationResult result, Objective objective) {
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(objective, "objective");

        double dropRate = result.dropRate();
        List<String> failures = new ArrayList<>();

        if (result.p95LatencyMs() > objective.maxP95LatencyMs()) {
            failures.add(String.format(Locale.ROOT,
                    "p95 latency %.2f ms exceeds budget %.2f ms",
                    result.p95LatencyMs(), objective.maxP95LatencyMs()));
        }
        if (dropRate > objective.maxDropRate()) {
            failures.add(String.format(Locale.ROOT,
                    "drop rate %.4f exceeds budget %.4f",
                    dropRate, objective.maxDropRate()));
        }

        return new Evaluation(failures.isEmpty(), result.p95LatencyMs(), dropRate, failures);
    }
}
