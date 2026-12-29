package ru.grioo.sysDesignGame.simulation;

import ru.grioo.sysDesignGame.domain.NodeConfig;
import ru.grioo.sysDesignGame.domain.NodeOutcome;
import ru.grioo.sysDesignGame.domain.SimRequest;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * Состояние узла во время одного прогона симуляции: занятые воркеры и FIFO-очередь ожидания.
 *
 * <p>Класс ничего не знает о времени и событиях: движок вызывает его ровно в трёх моментах —
 * запрос поступил ({@link #tryStartProcessing()} / {@link #tryEnqueue(QueuedRequest)})
 * и обработка завершилась ({@link #finishAndPollNext()}). Конфиг узла задаёт пределы:
 * {@code maxConcurrency} воркеров и {@code maxQueueSize} мест в очереди.
 */
public class NodeRuntime {

    /**
     * Запрос в обработке или очереди вместе с решением узла, принятым при поступлении.
     * Решение хранится рядом с запросом, чтобы не пересчитывать его при старте обработки из очереди.
     */
    public record QueuedRequest(SimRequest request, NodeOutcome outcome) {
        public QueuedRequest {
            Objects.requireNonNull(request, "request");
            Objects.requireNonNull(outcome, "outcome");
        }
    }

    private final NodeConfig config;
    private int busyWorkers;
    private final Deque<QueuedRequest> queue = new ArrayDeque<>();

    public NodeRuntime(NodeConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    /** Текущая длина очереди ожидания. */
    public int queueDepth() {
        return queue.size();
    }

    /** Число воркеров, занятых обработкой прямо сейчас. */
    public int busyWorkers() {
        return busyWorkers;
    }

    /**
     * Пытается занять свободного воркера.
     *
     * @return true, если воркер выделен и запрос можно запускать в обработку
     */
    public boolean tryStartProcessing() {
        if (busyWorkers < config.maxConcurrency()) {
            busyWorkers++;
            return true;
        }
        return false;
    }

    /**
     * Пытается поставить запрос в конец очереди.
     *
     * @return true, если в очереди нашлось место; false — очередь переполнена
     */
    public boolean tryEnqueue(QueuedRequest request) {
        if (queue.size() < config.maxQueueSize()) {
            queue.addLast(request);
            return true;
        }
        return false;
    }

    /**
     * Освобождает воркер после завершения обработки и, если очередь не пуста,
     * сразу занимает воркер следующим запросом из головы очереди.
     *
     * @return следующий запрос для запуска в обработку или null, если очередь пуста
     */
    public QueuedRequest finishAndPollNext() {
        if (busyWorkers <= 0) {
            throw new IllegalStateException("no busy workers to finish");
        }
        busyWorkers--;
        QueuedRequest next = queue.pollFirst();
        if (next != null) {
            busyWorkers++;
        }
        return next;
    }

    public NodeConfig getConfig() {
        return config;
    }
}
