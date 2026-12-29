package ru.grioo.sysDesignGame.Domain;

import org.junit.jupiter.api.Test;
import ru.grioo.sysDesignGame.domain.DropReason;
import ru.grioo.sysDesignGame.domain.Evaluation;
import ru.grioo.sysDesignGame.domain.Objective;
import ru.grioo.sysDesignGame.domain.ScenarioEvaluator;
import ru.grioo.sysDesignGame.domain.SimulationResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ScenarioEvaluatorTest {

    /** Результат без таймлайна: для оценщика важны только итоговые счётчики и персентили. */
    private static SimulationResult result(long total, long completed, long dropped,
                                           double p50, double p95, double p99) {
        return new SimulationResult(
                total, completed, dropped, p50, p95, p99,
                Map.of(DropReason.QUEUE_FULL, dropped),
                List.of()
        );
    }

    @Test
    void passesWhenLatencyAndDropsAreWithinBudget() {
        SimulationResult result = result(1000, 950, 50, 1.0, 2.0, 3.0);
        Evaluation evaluation = ScenarioEvaluator.evaluate(result, new Objective(5.0, 0.10));

        assertTrue(evaluation.passed());
        assertTrue(evaluation.failures().isEmpty());
        assertEquals(2.0, evaluation.p95LatencyMs());
        assertEquals(0.05, evaluation.dropRate(), 1e-9);
    }

    @Test
    void failsOnBothLatencyAndDropsAndExplainsWhy() {
        SimulationResult result = result(1000, 950, 50, 1.0, 2.0, 3.0);
        Evaluation evaluation = ScenarioEvaluator.evaluate(result, new Objective(1.5, 0.01));

        assertFalse(evaluation.passed());
        assertEquals(2, evaluation.failures().size());
        assertTrue(evaluation.failures().get(0).contains("p95 latency"));
        assertTrue(evaluation.failures().get(1).contains("drop rate"));
    }

    @Test
    void boundaryValuesPass() {
        SimulationResult result = result(100, 90, 10, 1.0, 2.0, 3.0);
        Evaluation evaluation = ScenarioEvaluator.evaluate(result, new Objective(2.0, 0.10));

        assertTrue(evaluation.passed(), "Exact budget values should not fail");
    }

    @Test
    void emptyRunHasZeroDropRateAndPasses() {
        SimulationResult result = result(0, 0, 0, 0.0, 0.0, 0.0);
        Evaluation evaluation = ScenarioEvaluator.evaluate(result, new Objective(1.0, 0.0));

        assertTrue(evaluation.passed());
        assertEquals(0.0, evaluation.dropRate());
    }
}
