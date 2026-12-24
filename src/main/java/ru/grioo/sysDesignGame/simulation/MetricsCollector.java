package ru.grioo.sysDesignGame.simulation;

import ru.grioo.sysDesignGame.domain.SimulationResult;
import ru.grioo.sysDesignGame.domain.TimeBucket;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MetricsCollector {
    private final long durationUs;
    private final long bucketSizeUs;
    private final int bucketCount;
    private final BucketAccumulator[] buckets;

    private long[] latenciesUs = new long[1024];
    private int latenciesCount = 0;

    public MetricsCollector(long durationUs, long bucketSizeUs) {
        if (durationUs <= 0) {
            throw new IllegalArgumentException("durationUs must be greater than 0");
        }
        if (bucketSizeUs <= 0) {
            throw new IllegalArgumentException("bucketSizeUs must be greater than 0");
        }
        this.durationUs = durationUs;
        this.bucketSizeUs = bucketSizeUs;
        this.bucketCount = (int) Math.ceilDiv(durationUs, bucketSizeUs);
        this.buckets = new BucketAccumulator[bucketCount];
        for (int i = 0; i < bucketCount; i++) {
            buckets[i] = new BucketAccumulator();
        }
    }

    public void recordSuccess(long timeUs, long latencyUs, int queueDepth) {
        addLatency(latencyUs);
        BucketAccumulator bucket = bucketAt(timeUs);
        if (bucket != null) {
            bucket.completed++;
            bucket.totalLatencyUs += latencyUs;
            bucket.updateMaxQueueDepth(queueDepth);
        }
    }

    public void recordDrop(long timeUs, int queueDepth) {
        BucketAccumulator bucket = bucketAt(timeUs);
        if (bucket != null) {
            bucket.dropped++;
            bucket.updateMaxQueueDepth(queueDepth);
        }
    }

    public void recordQueueDepth(long timeUs, int queueDepth) {
        BucketAccumulator bucket = bucketAt(timeUs);
        if (bucket != null) {
            bucket.updateMaxQueueDepth(queueDepth);
        }
    }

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
            double avgLatencyMs = acc.completed == 0 ? 0.0 : (acc.totalLatencyUs / (double) acc.completed) / 1_000.0;
            timeline.add(new TimeBucket(startUs, endUs, acc.completed, acc.dropped, avgLatencyMs, acc.maxQueueDepth));
        }

        return new SimulationResult(totalRequests, completedRequests, droppedRequests, p50Ms, p95Ms, p99Ms, timeline);
    }

    private BucketAccumulator bucketAt(long timeUs) {
        int idx = (int) (timeUs / bucketSizeUs);
        if (idx >= 0 && idx < bucketCount) {
            return buckets[idx];
        }
        return null;
    }

    private void addLatency(long latencyUs) {
        if (latenciesCount == latenciesUs.length) {
            latenciesUs = Arrays.copyOf(latenciesUs, latenciesUs.length * 2);
        }
        latenciesUs[latenciesCount++] = latencyUs;
    }

    private double percentileMs(long[] sortedUs, double p) {
        if (sortedUs.length == 0) {
            return 0.0;
        }
        int index = (int) Math.ceil(p * sortedUs.length) - 1;
        index = Math.clamp(index, 0, sortedUs.length - 1);
        return sortedUs[index] / 1000.0;
    }

    private static final class BucketAccumulator {
        long completed;
        long dropped;
        long totalLatencyUs;
        int maxQueueDepth;

        void updateMaxQueueDepth(int queueDepth) {
            if (queueDepth > maxQueueDepth) {
                maxQueueDepth = queueDepth;
            }
        }
    }
}
