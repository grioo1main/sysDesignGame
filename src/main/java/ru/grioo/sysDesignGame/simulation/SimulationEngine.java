package ru.grioo.sysDesignGame.simulation;

import ru.grioo.sysDesignGame.domain.*;


import java.util.*;

public class SimulationEngine {
    public SimulationResult run(LevelConfig level, NodeConfig appConfig, NodeConfig dbConfig) {
        Random random = new Random(level.seed());
        PriorityQueue<SimEvent> queue = new PriorityQueue<>();
        NodeRuntime app = new NodeRuntime(appConfig);
        NodeRuntime db = new NodeRuntime(dbConfig);

        long sequence = 0;
        long nextRequestId = 1;
        long totalRequests = 0;
        long completedRequests = 0;
        long droppedRequests = 0;

        long durationUs = level.durationUs();
        long bucketSizeUs = level.bucketSizeUs();
        double readRatio = level.readRatio();

        int bucketCount = (int) Math.ceilDiv(durationUs, bucketSizeUs);
        BucketAccumulator[] buckets = new BucketAccumulator[bucketCount];
        for (int i = 0; i < bucketCount; i++) {
            buckets[i] = new BucketAccumulator();
        }

        List<Long> latenciesUs = new ArrayList<>();

        // Затравка: первый внешний запрос
        long firstTimeUs = nextInterArrivalUs(random, level.rps());
        if (firstTimeUs < durationUs) {
            SimRequest firstRequest = createRequest(firstTimeUs, nextRequestId++, random, readRatio);
            queue.add(new SimEvent(firstTimeUs, sequence++, EventType.EXTERNAL_ARRIVAL, appConfig.id(), firstRequest));
        }

        while (!queue.isEmpty()) {
            SimEvent event = queue.poll();
            if (event == null) {
                break;
            }

            switch (event.type()) {
                case EXTERNAL_ARRIVAL -> {
                    totalRequests++;

                    // Планируем следующий внешний запрос
                    long nextTimeUs = event.timeUs() + nextInterArrivalUs(random, level.rps());
                    if (nextTimeUs < durationUs) {
                        SimRequest nextRequest = createRequest(nextTimeUs, nextRequestId++, random, readRatio);
                        queue.add(new SimEvent(nextTimeUs, sequence++, EventType.EXTERNAL_ARRIVAL, appConfig.id(), nextRequest));
                    }

                    // Отдаём текущий запрос в app
                    SimRequest current = event.request();
                    if (app.tryStartProcessing()) {
                        long finishTimeUs = event.timeUs() + appConfig.processingTimeUs(current.type());
                        queue.add(new SimEvent(finishTimeUs, sequence++, EventType.NODE_ARRIVAL, dbConfig.id(), current));
                    } else if (!app.tryEnqueue(current)) {
                        droppedRequests++;
                        recordDrop(buckets, event.timeUs(), bucketSizeUs, app.queueDepth() + db.queueDepth());
                    }
                }

                case NODE_ARRIVAL -> {
                    // app закончил с current -> освобождаем воркер app и берём следующего из очереди app
                    SimRequest nextFromApp = app.finishAndPollNext();
                    if (nextFromApp != null) {
                        long nextFinishUs = event.timeUs() + appConfig.processingTimeUs(nextFromApp.type());
                        queue.add(new SimEvent(nextFinishUs, sequence++, EventType.NODE_ARRIVAL, dbConfig.id(), nextFromApp));
                    }

                    // Передаём current в db
                    SimRequest current = event.request();
                    if (db.tryStartProcessing()) {
                        long finishTimeUs = event.timeUs() + dbConfig.processingTimeUs(current.type());
                        queue.add(new SimEvent(finishTimeUs, sequence++, EventType.PROCESSING_COMPLETE, dbConfig.id(), current));
                    } else if (!db.tryEnqueue(current)) {
                        droppedRequests++;
                        recordDrop(buckets, event.timeUs(), bucketSizeUs, app.queueDepth() + db.queueDepth());
                    }
                }

                case PROCESSING_COMPLETE -> {
                    // db закончил с current -> освобождаем воркер db и берём следующего из очереди db
                    SimRequest nextFromDb = db.finishAndPollNext();
                    if (nextFromDb != null) {
                        long nextFinishUs = event.timeUs() + dbConfig.processingTimeUs(nextFromDb.type());
                        queue.add(new SimEvent(nextFinishUs, sequence++, EventType.PROCESSING_COMPLETE, dbConfig.id(), nextFromDb));
                    }

                    // Фиксируем успешное завершение запроса
                    SimRequest current = event.request();
                    long latencyUs = event.timeUs() - current.createdAtUs();
                    completedRequests++;
                    latenciesUs.add(latencyUs);
                    recordSuccess(buckets, event.timeUs(), bucketSizeUs, latencyUs, app.queueDepth() + db.queueDepth());
                }
            }
        }

        // Считаем перцентили (p50, p95, p99)
        Collections.sort(latenciesUs);
        double p50Ms = percentileMs(latenciesUs, 0.50);
        double p95Ms = percentileMs(latenciesUs, 0.95);
        double p99Ms = percentileMs(latenciesUs, 0.99);

        // Собираем timeline из бакетов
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
    private SimRequest createRequest(long timeUs, long id, Random random, double readRatio) {
        RequestType type = random.nextDouble() < readRatio ? RequestType.READ : RequestType.WRITE;
        return new SimRequest(id, type, timeUs);
    }

    private long nextInterArrivalUs(Random random, double rps) {
        double u = Math.max(1e-12, 1.0 - random.nextDouble());
        double seconds = -Math.log(u) / rps;
        return Math.max(1L, (long) (seconds * 1_000_000.0));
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
    private void recordSuccess(BucketAccumulator[] buckets, long timeUs, long bucketSizeUs, long latencyUs, int queueDepth) {
        int idx = (int) (timeUs / bucketSizeUs);
        if (idx >= 0 && idx < buckets.length) {
            buckets[idx].recordSuccess(latencyUs, queueDepth);
        }
    }

    private void recordDrop(BucketAccumulator[] buckets, long timeUs, long bucketSizeUs, int queueDepth) {
        int idx = (int) (timeUs / bucketSizeUs);
        if (idx >= 0 && idx < buckets.length) {
            buckets[idx].dropped++;
            if (queueDepth > buckets[idx].maxQueueDepth) {
                buckets[idx].maxQueueDepth = queueDepth;
            }
        }
    }

    private double percentileMs(List<Long> sortedUs, double p) {
        if (sortedUs.isEmpty()) {
            return 0.0;
        }
        int index = (int) Math.ceil(p * sortedUs.size()) - 1;
        index = Math.clamp(index, 0, sortedUs.size() - 1);
        return sortedUs.get(index) / 1_000.0;
    }

}
