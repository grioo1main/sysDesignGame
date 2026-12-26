package ru.grioo.sysDesignGame.domain;

public record  SimRequest(
        long id,
        RequestType type,
        long createdAtUs
) {
}