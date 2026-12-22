package ru.grioo.sysDesignGame.simulation;

import ru.grioo.sysDesignGame.domain.NodeConfig;
import ru.grioo.sysDesignGame.domain.SimRequest;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

public class NodeRuntime {
    private final NodeConfig config;
    private int busyWorkers = 0;
    private final Deque<SimRequest> queue = new ArrayDeque<>();

    public NodeRuntime(NodeConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    public int queueDepth() {
        return queue.size();
    }

    public boolean tryStartProcessing() {
        if (busyWorkers < config.maxConcurrency()) {
            busyWorkers++;
            return true;
        }
        return false;
    }

    public boolean tryEnqueue(SimRequest request) {
        if (queue.size() < config.maxQueueSize()) {
            queue.addLast(request);
            return true;
        }
        return false;
    }

    public SimRequest finishAndPollNext() {
        if (busyWorkers <= 0) {
            throw new IllegalStateException("no busy workers to finish");
        }
        busyWorkers--;
        SimRequest next = queue.pollFirst();
        if (next != null) {
            busyWorkers++;
        }
        return next;
    }

    public NodeConfig getConfig() {
        return config;
    }
}