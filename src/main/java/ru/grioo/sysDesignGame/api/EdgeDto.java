package ru.grioo.sysDesignGame.api;

/**
 * Описание ребра топологии в JSON-запросе.
 *
 * <p>{@code fromPort} необязателен: если его нет, ребро выходит из порта OUT.
 */
public record EdgeDto(
        String from,
        String fromPort,
        String to
) {
}
