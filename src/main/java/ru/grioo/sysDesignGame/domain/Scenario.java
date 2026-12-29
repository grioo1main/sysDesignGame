package ru.grioo.sysDesignGame.domain;

import java.util.Objects;

/**
 * Сценарий игры: уровень трафика, топология архитектуры и цель, которую она должна выдержать.
 *
 * <p>Уровень отвечает на вопрос «какая нагрузка», топология — «какая система»,
 * цель — «что считается успехом». Всё вместе — один эксперимент.
 */
public record Scenario(
        String name,
        LevelConfig level,
        Topology topology,
        Objective objective
) {

    public Scenario {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be null or blank");
        }
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(topology, "topology");
        Objects.requireNonNull(objective, "objective");
    }
}
