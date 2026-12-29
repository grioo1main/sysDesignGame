package ru.grioo.sysDesignGame.api;

import ru.grioo.sysDesignGame.domain.Objective;

import java.util.List;

/**
 * Тело запроса на симуляцию: уровень трафика, топология и необязательная цель.
 *
 * <p>Поля уровня совпадают с {@link ru.grioo.sysDesignGame.domain.LevelConfig},
 * топология описывается списками узлов и рёбер. Если {@code objective} задан,
 * в ответ добавляется оценка прохождения цели.
 */
public record SimulationRequestDto(
        String name,
        long durationUs,
        double rps,
        double readRatio,
        long bucketSizeUs,
        long seed,
        String entryNodeId,
        List<NodeDto> nodes,
        List<EdgeDto> edges,
        Objective objective
) {
}
