package ru.grioo.sysDesignGame.api;

import java.util.List;

public class Level extends SimulateLevel{
    final String description;
    final String name;
    final int id;
    final int rps;
    final List<SimulateRequest> defaultRequests = List.of(
            new SimulateRequest(0, 1 , false , false , false),
            new SimulateRequest(0, 2 , true , false , false)
    );

    public Level(int rps, List<SimulateRequest> defaultRequests, String description, String name, int id, int rps1) {
        super(rps, defaultRequests);
        this.description = description;
        this.name = name;
        this.id = id;
        this.rps = rps1;
    }
}
