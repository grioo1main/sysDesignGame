package ru.grioo.sysDesignGame.api;

public abstract class Component {
    int workers;
    int taskQueue;
    long serverTime;

    public Component(int workers, int taskQueue, long serverTime) {
        this.workers = workers;
        this.taskQueue = taskQueue;
        this.serverTime = serverTime;
    }

    public int getWorkers() {
        return workers;
    }

    public void setWorkers(int workers) {
        this.workers = workers;
    }

    public int getTaskQueue() {
        return taskQueue;
    }

    public void setTaskQueue(int taskQueue) {
        this.taskQueue = taskQueue;
    }

    public long getServerTime() {
        return serverTime;
    }

    public void setServerTime(long serverTime) {
        this.serverTime = serverTime;
    }
}
