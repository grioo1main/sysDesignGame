package ru.grioo.sysDesignGame.domain;

public interface NodeConfig {
    String id();
    int maxConcurrency();
    int maxQueueSize();
}
