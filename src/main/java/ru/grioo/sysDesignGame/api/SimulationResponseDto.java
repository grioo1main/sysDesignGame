package ru.grioo.sysDesignGame.api;

import ru.grioo.sysDesignGame.domain.Evaluation;
import ru.grioo.sysDesignGame.domain.SimulationResult;

/**
 * Ответ на запрос симуляции.
 *
 * @param result итоговые метрики прогона
 * @param evaluation оценка относительно цели сценария; {@code null}, если цель не задана
 */
public record SimulationResponseDto(
        SimulationResult result,
        Evaluation evaluation
) {
}
