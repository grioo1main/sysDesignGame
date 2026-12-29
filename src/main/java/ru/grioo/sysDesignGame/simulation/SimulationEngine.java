package ru.grioo.sysDesignGame.simulation;

import ru.grioo.sysDesignGame.domain.DropReason;
import ru.grioo.sysDesignGame.domain.LevelConfig;
import ru.grioo.sysDesignGame.domain.NodeConfig;
import ru.grioo.sysDesignGame.domain.NodeOutcome;
import ru.grioo.sysDesignGame.domain.RequestType;
import ru.grioo.sysDesignGame.domain.SimRequest;
import ru.grioo.sysDesignGame.domain.SimulationResult;
import ru.grioo.sysDesignGame.domain.Topology;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Random;

/**
 * Дискретно-событийный движок симуляции.
 *
 * <p>Движок исполняет граф топологии целиком. В очереди событий живут только два типа событий:
 * <ul>
 *   <li>{@link EventType#EXTERNAL_ARRIVAL} — внешний запрос пришёл на входной узел;</li>
 *   <li>{@link EventType#PROCESSING_COMPLETE} — узел закончил обработку запроса.</li>
 * </ul>
 *
 * <p>Путь запроса по графу: при поступлении на узел он либо сразу занимает воркер, либо встаёт
 * в очередь, либо теряется (очередь заполнена). Когда обработка завершилась, запрос уходит
 * в следующий узел по порту из решения узла ({@link NodeOutcome#port()}) или по порту
 * по умолчанию (тип запроса READ/WRITE, затем OUT). Узел без исходящих рёбер — лист,
 * на нём запрос считается успешно завершённым. Если у узла есть рёбра, но подходящего порта нет,
 * запрос теряется с причиной {@link DropReason#NO_ROUTE}.
 *
 * <p>Если на один порт выходит несколько рёбер, цели выбираются по кругу (round-robin)
 * в детерминированном порядке. Один запрос всегда идёт по одному пути: fan-out и join
 * не поддерживаются.
 *
 * <p>Экземпляр движка не хранит состояния между запусками: всё состояние прогона живёт
 * в {@link SimulationRun}.
 */
public class SimulationEngine {

    /**
     * Запускает симуляцию уровня на заданной топологии.
     *
     * @param level параметры нагрузки и генерации трафика
     * @param topology проверенная топология архитектуры
     * @return итоговые метрики прогона
     */
    public SimulationResult run(LevelConfig level, Topology topology) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(topology, "topology");
        return new SimulationRun(level, topology).execute();
    }

    /**
     * Состояние и логика одного прогона. Отдельный класс нужен, чтобы движок был потокобезопасен
     * и не тащил поля прогона в долгоживущий объект.
     */
    private static final class SimulationRun {

        private final LevelConfig level;
        private final Topology topology;
        private final Random random;
        private final PriorityQueue<SimEvent> eventQueue = new PriorityQueue<>();
        private final Map<String, NodeRuntime> runtimes = new LinkedHashMap<>();
        /** Курсор round-robin для каждой пары (узел, порт). */
        private final Map<String, Integer> roundRobinCursor = new HashMap<>();
        private final MetricsCollector metrics;

        private long sequence = 0;
        private long nextRequestId = 1;
        private long totalRequests = 0;
        private long completedRequests = 0;
        private long droppedRequests = 0;

        SimulationRun(LevelConfig level, Topology topology) {
            this.level = level;
            this.topology = topology;
            this.random = new Random(level.seed());
            this.metrics = new MetricsCollector(level.durationUs(), level.bucketSizeUs());
            for (Map.Entry<String, NodeConfig> entry : topology.getNodes().entrySet()) {
                runtimes.put(entry.getKey(), new NodeRuntime(entry.getValue()));
            }
        }

        /**
         * Главный цикл: пока в очереди есть события, извлекаем ближайшее и обрабатываем.
         * После окончания генерации трафика очередь продолжает опустошаться — запросы,
         * уже попавшие в систему, дообрабатываются.
         */
        SimulationResult execute() {
            scheduleFirstArrival();

            while (!eventQueue.isEmpty()) {
                SimEvent event = eventQueue.poll();
                switch (event.type()) {
                    case EXTERNAL_ARRIVAL -> handleExternalArrival(event);
                    case PROCESSING_COMPLETE -> handleProcessingComplete(event);
                }
            }

            return metrics.buildResult(totalRequests, completedRequests, droppedRequests);
        }

        /**
         * Затравка генератора: планирует первый внешний запрос.
         * Межприбытийный интервал — экспоненциальное распределение (пуассоновский поток).
         */
        private void scheduleFirstArrival() {
            long firstTimeUs = nextInterArrivalUs();
            if (firstTimeUs >= level.durationUs()) {
                return;
            }
            eventQueue.add(new SimEvent(
                    firstTimeUs,
                    sequence++,
                    EventType.EXTERNAL_ARRIVAL,
                    topology.getEntryNodeId(),
                    createRequest(firstTimeUs),
                    null
            ));
        }

        /**
         * Обработка внешнего прибытия: учитываем запрос, планируем следующее прибытие
         * и пытаемся принять текущий запрос на входной узел.
         */
        private void handleExternalArrival(SimEvent event) {
            totalRequests++;

            long nextTimeUs = event.timeUs() + nextInterArrivalUs();
            if (nextTimeUs < level.durationUs()) {
                eventQueue.add(new SimEvent(
                        nextTimeUs,
                        sequence++,
                        EventType.EXTERNAL_ARRIVAL,
                        topology.getEntryNodeId(),
                        createRequest(nextTimeUs),
                        null
                ));
            }

            admit(event.nodeId(), event.request(), event.timeUs());
        }

        /**
         * Обработка завершения на узле: освобождаем воркер и запускаем следующий запрос из очереди,
         * затем маршрутизируем завершённый запрос дальше.
         */
        private void handleProcessingComplete(SimEvent event) {
            String nodeId = event.nodeId();
            NodeRuntime runtime = runtimes.get(nodeId);

            NodeRuntime.QueuedRequest next = runtime.finishAndPollNext();
            if (next != null) {
                scheduleCompletion(nodeId, next, event.timeUs());
            }

            routeCompleted(nodeId, event.request(), event.outcome(), event.timeUs());
        }

        /**
         * Пытается принять запрос на узле: занять свободный воркер, поставить в очередь
         * или потерять с причиной QUEUE_FULL.
         *
         * <p>Решение узла (время обработки и порт) принимается здесь, в момент поступления,
         * и дальше следует за запросом.
         */
        private void admit(String nodeId, SimRequest request, long timeUs) {
            NodeRuntime runtime = runtimes.get(nodeId);
            NodeOutcome outcome = runtime.getConfig().decide(request, random);
            NodeRuntime.QueuedRequest entry = new NodeRuntime.QueuedRequest(request, outcome);

            if (runtime.tryStartProcessing()) {
                scheduleCompletion(nodeId, entry, timeUs);
            } else if (runtime.tryEnqueue(entry)) {
                metrics.recordQueueDepth(timeUs, nodeId, runtime.queueDepth());
            } else {
                drop(timeUs, nodeId, DropReason.QUEUE_FULL);
            }
        }

        /**
         * Планирует событие завершения обработки: момент старта плюс время из решения узла.
         */
        private void scheduleCompletion(String nodeId, NodeRuntime.QueuedRequest entry, long startTimeUs) {
            long finishTimeUs = startTimeUs + entry.outcome().processingTimeUs();
            eventQueue.add(new SimEvent(
                    finishTimeUs,
                    sequence++,
                    EventType.PROCESSING_COMPLETE,
                    nodeId,
                    entry.request(),
                    entry.outcome()
            ));
        }

        /**
         * Маршрутизирует завершённый запрос: терминальный исход завершает путь,
         * иначе выбирается порт (явный из решения или по умолчанию) и цель среди его рёбер.
         * Если подходящего порта нет — либо запрос завершил путь (лист), либо теряется с NO_ROUTE.
         */
        private void routeCompleted(String nodeId, SimRequest request, NodeOutcome outcome, long timeUs) {
            if (outcome.terminal()) {
                complete(nodeId, request, timeUs);
                return;
            }

            String port = resolvePort(nodeId, request, outcome);
            if (port == null) {
                completeOrDrop(nodeId, request, timeUs);
                return;
            }

            List<String> targets = topology.nextNodes(nodeId, port);
            if (targets.isEmpty()) {
                completeOrDrop(nodeId, request, timeUs);
                return;
            }

            String target = selectTarget(nodeId, port, targets);
            admit(target, request, timeUs);
        }

        /**
         * Выбирает выходной порт. Явный порт из решения узла (например, MISS у кэша)
         * имеет приоритет. Иначе сначала пробуется порт по типу запроса (READ/WRITE),
         * затем порт по умолчанию OUT.
         */
        private String resolvePort(String nodeId, SimRequest request, NodeOutcome outcome) {
            if (outcome.port() != null) {
                return outcome.port();
            }
            String typePort = request.type().name();
            if (!topology.nextNodes(nodeId, typePort).isEmpty()) {
                return typePort;
            }
            if (!topology.nextNodes(nodeId, "OUT").isEmpty()) {
                return "OUT";
            }
            return null;
        }

        /**
         * Узел без исходящих рёбер — конец пути, запрос успешен. Если рёбра есть,
         * но подходящего порта нет — это ошибка топологии, запрос теряется с NO_ROUTE.
         */
        private void completeOrDrop(String nodeId, SimRequest request, long timeUs) {
            if (topology.hasOutgoingEdges(nodeId)) {
                drop(timeUs, nodeId, DropReason.NO_ROUTE);
            } else {
                complete(nodeId, request, timeUs);
            }
        }

        /**
         * Фиксирует успешное завершение запроса на узле: полная задержка считается
         * от момента создания запроса до текущего момента.
         */
        private void complete(String nodeId, SimRequest request, long timeUs) {
            completedRequests++;
            metrics.recordSuccess(timeUs, nodeId, timeUs - request.createdAtUs());
        }

        /**
         * Выбирает цель среди нескольких рёбер одного порта по кругу.
         * Курсор хранится на пару (узел, порт) и сдвигается на каждом запросе.
         */
        private String selectTarget(String nodeId, String port, List<String> targets) {
            if (targets.size() == 1) {
                return targets.get(0);
            }
            String key = nodeId + "\u0000" + port;
            int cursor = roundRobinCursor.getOrDefault(key, 0);
            String target = targets.get(cursor % targets.size());
            roundRobinCursor.put(key, cursor + 1);
            return target;
        }

        /**
         * Учитывает потерю запроса в счётчиках и метриках.
         */
        private void drop(long timeUs, String nodeId, DropReason reason) {
            droppedRequests++;
            metrics.recordDrop(timeUs, nodeId, runtimes.get(nodeId).queueDepth(), reason);
        }

        /**
         * Создаёт внешний запрос со случайным типом по доле чтений из уровня.
         */
        private SimRequest createRequest(long timeUs) {
            RequestType type = random.nextDouble() < level.readRatio() ? RequestType.READ : RequestType.WRITE;
            return new SimRequest(nextRequestId++, type, timeUs);
        }

        /**
         * Экспоненциальный межприбытийный интервал в микросекундах.
         * Минимум 1 мкс — защита от нулевого интервала при округлении.
         */
        private long nextInterArrivalUs() {
            double u = 1.0 - random.nextDouble();
            double seconds = -Math.log(u) / level.rps();
            return Math.max(1L, (long) (seconds * 1_000_000.0));
        }
    }
}
