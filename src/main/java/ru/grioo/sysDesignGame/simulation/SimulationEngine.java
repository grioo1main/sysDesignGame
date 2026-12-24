package ru.grioo.sysDesignGame.simulation;

import ru.grioo.sysDesignGame.domain.*;

import java.util.PriorityQueue;
import java.util.Random;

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
        MetricsController metrics = new MetricsController(bucketCount);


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
                        metrics.recordDrop(event.timeUs(), bucketSizeUs, app.queueDepth() + db.queueDepth());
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
                        metrics.recordDrop(event.timeUs(), bucketSizeUs, app.queueDepth() + db.queueDepth());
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
                    metrics.addLatencyUs(latencyUs);
                    metrics.recordSuccess(event.timeUs(), bucketSizeUs, latencyUs, app.queueDepth() + db.queueDepth());
                }
            }
        }
        SimulationResult result = metrics.mainLoop(bucketSizeUs, durationUs, totalRequests, completedRequests, droppedRequests);
        return result;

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


}
