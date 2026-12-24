package ru.grioo.sysDesignGame.simulation;

import ru.grioo.sysDesignGame.domain.SimulationResult;
import ru.grioo.sysDesignGame.domain.TimeBucket;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MetricsController {
    private int bucketCount;
    private BucketAccumulator[] buckets;
    List<Long> latenciesUs;
    private double p50Ms;
    private double p95Ms;
    private double p99Ms;

    public MetricsController(int bucketCount) {
        this.bucketCount = bucketCount;
        buckets = new BucketAccumulator[bucketCount];
        for (int i = 0; i < bucketCount; i++) {
            buckets[i] = new BucketAccumulator();
        }
        latenciesUs = new ArrayList<>();

    }
    public SimulationResult mainLoop(long bucketSizeUs, long durationUs, long totalRequests, long completedRequests, long droppedRequests) {
        computePercentiles();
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

    public void recordSuccess(long timeUs, long bucketSizeUs, long latencyUs, int queueDepth) {
        int idx = (int) (timeUs / bucketSizeUs);
        if (idx >= 0 && idx < buckets.length) {
            buckets[idx].recordSuccess(latencyUs, queueDepth);
        }
    }

    public void recordDrop(long timeUs, long bucketSizeUs, int queueDepth) {
        int idx = (int) (timeUs / bucketSizeUs);
        if (idx >= 0 && idx < buckets.length) {
            buckets[idx].dropped++;
            if (queueDepth > buckets[idx].maxQueueDepth) {
                buckets[idx].maxQueueDepth = queueDepth;
            }
        }
    }

    public void computePercentiles() {
        if (latenciesUs.isEmpty()) {
            p50Ms = 0.0;
            p95Ms = 0.0;
            p99Ms = 0.0;
            return;
        }

        Collections.sort(latenciesUs);
        p50Ms = percentileMs(latenciesUs, 0.50);
        p95Ms = percentileMs(latenciesUs, 0.95);
        p99Ms = percentileMs(latenciesUs, 0.99);
    }

    private double percentileMs(List<Long> sortedUs, double p) {
        int index = (int) Math.ceil(p * sortedUs.size()) - 1;
        index = Math.clamp(index, 0, sortedUs.size() - 1);
        return sortedUs.get(index) / 1000.0;
    }




    public int getBucketCount() {
        return bucketCount;
    }

    public void setBucketCount(int bucketCount) {
        this.bucketCount = bucketCount;
    }

    public void addLatencyUs(long latencyUs) {
        latenciesUs.add(latencyUs);
    }


    private static final class BucketAccumulator {
        long completed;
        long dropped;
        long totalLatencyUs;
        int maxQueueDepth;

        void recordSuccess(long latencyUs, int queueDepth) {
            completed++;
            totalLatencyUs += latencyUs;
            if (queueDepth > maxQueueDepth) {
                maxQueueDepth = queueDepth;
            }
        }
    }

}
