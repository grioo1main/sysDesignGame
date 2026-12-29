package ru.grioo.sysDesignGame.simulation;

import ru.grioo.sysDesignGame.domain.DropReason;
import ru.grioo.sysDesignGame.domain.SimulationResult;
import ru.grioo.sysDesignGame.domain.TimeBucket;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Сборщик метрик одного прогона симуляции.
 *
 * <p>Копит две вещи: выборку задержек завершённых запросов (для персентилей) и таймлайн
 * по временным бакетам (завершения, потери, средняя задержка, глубина очередей, разбивка по узлам).
 *
 * <p>События, случившиеся после {@code durationUs} (запросы, которые ещё обрабатывались
 * на момент окончания генерации трафика), относятся в последний бакет: иначе суммы по таймлайну
 * не сходились бы с итоговыми счётчиками.
 */
public class MetricsCollector {

    private final long durationUs;
    private final long bucketSizeUs;
    private final int bucketCount;
    private final BucketAccumulator[] buckets;
    private final Map<DropReason, Long> dropsByReason = new EnumMap<>(DropReason.class);

    private long[] latenciesUs = new long[1024];
    private int latenciesCount = 0;

    public MetricsCollector(long durationUs, long bucketSizeUs) {
        if (durationUs <= 0) {
            throw new IllegalArgumentException("durationUs must be greater than 0");
        }
        if (bucketSizeUs <= 0) {
            throw new IllegalArgumentException("bucketSizeUs must be greater than 0");
        }
        long count = Math.ceilDiv(durationUs, bucketSizeUs);
        if (count > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Too many buckets: " + count);
        }
        this.durationUs = durationUs;
        this.bucketSizeUs = bucketSizeUs;
        this.bucketCount = (int) count;
        this.buckets = new BucketAccumulator[bucketCount];
        for (int i = 0; i < bucketCount; i++) {
            buckets[i] = new BucketAccumulator();
        }
        for (DropReason reason : DropReason.values()) {
            dropsByReason.put(reason, 0L);
        }
    }

    /**
     * Фиксирует успешное завершение запроса на узле-листе.
     *
     * @param timeUs момент завершения
     * @param nodeId узел, на котором запрос завершил путь
     * @param latencyUs полное время от создания запроса до завершения
     */
    public void recordSuccess(long timeUs, String nodeId, long latencyUs) {
        Objects.requireNonNull(nodeId, "nodeId");
        if (latencyUs < 0) {
            throw new IllegalArgumentException("latencyUs must be >= 0");
        }
        addLatency(latencyUs);
        BucketAccumulator bucket = bucketAt(timeUs);
        bucket.completed++;
        bucket.totalLatencyUs += latencyUs;
        bucket.completedByNode.merge(nodeId, 1L, Long::sum);
    }

    /**
     * Фиксирует потерю запроса на узле с указанной причиной.
     *
     * @param queueDepth глубина очереди узла в момент потери
     */
    public void recordDrop(long timeUs, String nodeId, int queueDepth, DropReason reason) {
        Objects.requireNonNull(nodeId, "nodeId");
        Objects.requireNonNull(reason, "reason");
        dropsByReason.merge(reason, 1L, Long::sum);
        BucketAccumulator bucket = bucketAt(timeUs);
        bucket.dropped++;
        bucket.updateMaxQueueDepth(nodeId, queueDepth);
        bucket.droppedByNode.merge(nodeId, 1L, Long::sum);
    }

    /** Обновляет наблюдённую максимальную глубину очереди узла в бакете. */
    public void recordQueueDepth(long timeUs, String nodeId, int queueDepth) {
        Objects.requireNonNull(nodeId, "nodeId");
        bucketAt(timeUs).updateMaxQueueDepth(nodeId, queueDepth);
    }

    /**
     * Собирает итоговый результат прогона.
     *
     * @param totalRequests всего внешних запросов
     * @param completedRequests успешно завершённых
     * @param droppedRequests потерянных
     */
    public SimulationResult buildResult(long totalRequests, long completedRequests, long droppedRequests) {
        long[] sorted = Arrays.copyOf(latenciesUs, latenciesCount);
        Arrays.sort(sorted);
        double p50Ms = percentileMs(sorted, 0.50);
        double p95Ms = percentileMs(sorted, 0.95);
        double p99Ms = percentileMs(sorted, 0.99);

        List<TimeBucket> timeline = new ArrayList<>(bucketCount);
        for (int i = 0; i < bucketCount; i++) {
            BucketAccumulator acc = buckets[i];
            long startUs = i * bucketSizeUs;
            long endUs = Math.min(durationUs, (i + 1) * bucketSizeUs);
            double avgLatencyMs = acc.completed == 0
                    ? 0.0
                    : (acc.totalLatencyUs / (double) acc.completed) / 1_000.0;
            timeline.add(new TimeBucket(
                    startUs,
                    endUs,
                    acc.completed,
                    acc.dropped,
                    avgLatencyMs,
                    acc.maxQueueDepth(),
                    acc.maxQueueDepthByNode,
                    acc.completedByNode,
                    acc.droppedByNode
            ));
        }

        return new SimulationResult(
                totalRequests,
                completedRequests,
                droppedRequests,
                p50Ms,
                p95Ms,
                p99Ms,
                new EnumMap<>(dropsByReason),
                timeline
        );
    }

    /**
     * Находит бакет для момента времени. Время за пределами durationUs относится в последний бакет.
     */
    private BucketAccumulator bucketAt(long timeUs) {
        if (timeUs < 0) {
            throw new IllegalArgumentException("timeUs must be >= 0");
        }
        long idx = timeUs / bucketSizeUs;
        if (idx >= bucketCount) {
            idx = bucketCount - 1L;
        }
        return buckets[(int) idx];
    }

    private void addLatency(long latencyUs) {
        if (latenciesCount == latenciesUs.length) {
            latenciesUs = Arrays.copyOf(latenciesUs, latenciesUs.length * 2);
        }
        latenciesUs[latenciesCount++] = latencyUs;
    }

    /**
     * Персентиль по отсортированному массиву (метод ближайшего ранга: ceil(p * n) - 1).
     */
    private static double percentileMs(long[] sortedUs, double p) {
        if (sortedUs.length == 0) {
            return 0.0;
        }
        int index = (int) Math.ceil(p * sortedUs.length) - 1;
        index = Math.clamp(index, 0, sortedUs.length - 1);
        return sortedUs[index] / 1_000.0;
    }

    /**
     * Накопитель по одному бакету. Разбивка по узлам хранится в LinkedHashMap,
     * чтобы порядок обхода был детерминированным.
     */
    private static final class BucketAccumulator {
        long completed;
        long dropped;
        long totalLatencyUs;
        final Map<String, Integer> maxQueueDepthByNode = new LinkedHashMap<>();
        final Map<String, Long> completedByNode = new LinkedHashMap<>();
        final Map<String, Long> droppedByNode = new LinkedHashMap<>();

        void updateMaxQueueDepth(String nodeId, int queueDepth) {
            if (queueDepth < 0) {
                throw new IllegalArgumentException("queueDepth must be >= 0");
            }
            maxQueueDepthByNode.merge(nodeId, queueDepth, Math::max);
        }

        int maxQueueDepth() {
            int max = 0;
            for (int depth : maxQueueDepthByNode.values()) {
                if (depth > max) {
                    max = depth;
                }
            }
            return max;
        }
    }
}
