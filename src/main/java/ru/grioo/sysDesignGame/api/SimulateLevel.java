package ru.grioo.sysDesignGame.api;

import java.util.List;

public abstract class SimulateLevel {
    public SimulateLevel(int rps, int level, List<SimulateRequest> defaultRequests) {
        this.rps = rps;
        this.defaultRequests = defaultRequests;
    }

    int rps;
    List<SimulateRequest> defaultRequests;
}
