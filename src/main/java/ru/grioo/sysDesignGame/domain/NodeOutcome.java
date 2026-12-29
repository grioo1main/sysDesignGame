package ru.grioo.sysDesignGame.domain;

/**
 * Решение узла по конкретному запросу, принятое в момент его поступления на узел:
 * сколько времени займёт обработка и что делать с запросом после завершения.
 *
 * <p>Возможны три исхода:
 * <ul>
 *   <li>{@link #of(long)} — маршрутизация по умолчанию: порт по типу запроса (READ/WRITE), затем OUT;</li>
 *   <li>{@link #toPort(long, String)} — явный порт (например, MISS у кэша);</li>
 *   <li>{@link #terminal(long)} — запрос завершает путь на этом узле (например, HIT у кэша).</li>
 * </ul>
 *
 * <p>Решение фиксируется один раз на входе в узел: для кэша время обработки и исход
 * (hit/miss) связаны одним броском, пересчитывать их позже нельзя.
 *
 * @param processingTimeUs время обработки в микросекундах, должно быть >= 0
 * @param port явный порт маршрутизации; {@code null} — порт по умолчанию или завершение пути
 * @param terminal true, если запрос завершается на этом узле и дальше не идёт
 */
public record NodeOutcome(long processingTimeUs, String port, boolean terminal) {

    public NodeOutcome {
        if (processingTimeUs < 0) {
            throw new IllegalArgumentException("processingTimeUs must be >= 0");
        }
        if (port != null && port.isBlank()) {
            throw new IllegalArgumentException("port must not be blank when specified");
        }
        if (terminal && port != null) {
            throw new IllegalArgumentException("terminal outcome must not specify a port");
        }
    }

    /** Маршрутизация по умолчанию: тип запроса, затем OUT. */
    public static NodeOutcome of(long processingTimeUs) {
        return new NodeOutcome(processingTimeUs, null, false);
    }

    /** Маршрутизация в явный порт. */
    public static NodeOutcome toPort(long processingTimeUs, String port) {
        if (port == null) {
            throw new IllegalArgumentException("port must not be null, use of() or terminal()");
        }
        return new NodeOutcome(processingTimeUs, port, false);
    }

    /** Запрос завершает путь на этом узле. */
    public static NodeOutcome terminal(long processingTimeUs) {
        return new NodeOutcome(processingTimeUs, null, true);
    }
}
