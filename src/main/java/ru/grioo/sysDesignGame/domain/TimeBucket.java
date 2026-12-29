package ru.grioo.sysDesignGame.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Сводка одного временного интервала [startUs, endUs) из таймлайна симуляции.
 *
 * <p>Помимо общих счётчиков хранит разбивку по узлам: кто сколько запросов завершил/потерял
 * и какой максимальной глубины достигла очередь каждого узла. Это позволяет увидеть,
 * куда реально ушёл трафик и где стоит узкое место.
 *
 * @param completed число успешно завершённых запросов в интервале
 * @param dropped число потерянных запросов в интервале
 * @param avgLatencyMs средняя задержка завершённых запросов в миллисекундах (0, если завершений нет)
 * @param maxQueueDepth максимальная глубина очереди среди всех узлов за интервал
 * @param maxQueueDepthByNode максимальная глубина очереди по узлам
 * @param completedByNode число завершённых запросов по узлам (узел-лист, где запрос завершил путь)
 * @param droppedByNode число потерянных запросов по узлам
 */
public record TimeBucket(
        long startUs,
        long endUs,
        long completed,
        long dropped,
        double avgLatencyMs,
        int maxQueueDepth,
        Map<String, Integer> maxQueueDepthByNode,
        Map<String, Long> completedByNode,
        Map<String, Long> droppedByNode
) {

    public TimeBucket {
        maxQueueDepthByNode = immutableCopy(maxQueueDepthByNode);
        completedByNode = immutableCopy(completedByNode);
        droppedByNode = immutableCopy(droppedByNode);
    }

    private static <V> Map<String, V> immutableCopy(Map<String, V> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }
}
