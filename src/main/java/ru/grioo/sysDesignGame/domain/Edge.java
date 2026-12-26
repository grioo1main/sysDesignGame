package ru.grioo.sysDesignGame.domain;

public record Edge(String from, String fromPort, String to) {

    public Edge {
        if (from == null || from.isBlank()) {
            throw new IllegalArgumentException("from must not be null or blank");
        }
        if (fromPort == null || fromPort.isBlank()) {
            throw new IllegalArgumentException("fromPort must not be null or blank");
        }
        if (to == null || to.isBlank()) {
            throw new IllegalArgumentException("to must not be null or blank");
        }
    }

    public Edge(String from, String to) {
        this(from, "OUT", to);
    }
}
