package ru.grioo.sysDesignGame.api;

import org.junit.jupiter.api.Test;
import ru.grioo.sysDesignGame.domain.Objective;
import ru.grioo.sysDesignGame.simulation.SimulationEngine;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SimulationControllerTest {

    private final SimulationController controller = new SimulationController(new SimulationEngine());

    private static NodeDto app(String id) {
        return new NodeDto("app", id, 10, 100, 2_000L, null, null, null, null);
    }

    private static NodeDto db(String id) {
        return new NodeDto("db", id, 10, 100, 5_000L, false, null, null, null, null);
    }

    @Test
    void runsLinearTopologyWithoutObjective() {
        SimulationRequestDto request = new SimulationRequestDto(
                "Linear", 5_000_000L, 100.0, 0.8, 1_000_000L, 42L,
                "app-1",
                List.of(app("app-1"), db("db-1")),
                List.of(new EdgeDto("app-1", null, "db-1")),
                null
        );

        SimulationResponseDto response = controller.simulate(request);

        assertNotNull(response.result());
        assertNull(response.evaluation());
        assertTrue(response.result().totalRequests() > 0);
        assertEquals(0, response.result().droppedRequests());
        assertEquals(response.result().totalRequests(), response.result().completedRequests());
        assertTrue(response.result().p50LatencyMs() >= 7.0);
    }

    @Test
    void returnsEvaluationWhenObjectiveIsProvided() {
        SimulationRequestDto request = new SimulationRequestDto(
                "Evaluated", 5_000_000L, 100.0, 0.8, 1_000_000L, 42L,
                "app-1",
                List.of(app("app-1"), db("db-1")),
                List.of(new EdgeDto("app-1", null, "db-1")),
                new Objective(20.0, 0.0)
        );

        SimulationResponseDto response = controller.simulate(request);

        assertNotNull(response.evaluation());
        assertTrue(response.evaluation().passed());
        assertEquals(0.0, response.evaluation().dropRate());
    }

    @Test
    void supportsCacheAndLoadBalancerNodes() {
        NodeDto cache = new NodeDto("cache", "cache-1", 10, 100, null, null, 1.0, 1_000L, 3_000L);
        NodeDto lb = new NodeDto("lb", "lb-1", 100, 100, null, null, null, null, null);
        SimulationRequestDto request = new SimulationRequestDto(
                "Cache + replicas", 5_000_000L, 200.0, 1.0, 1_000_000L, 42L,
                "app-1",
                List.of(app("app-1"), cache, lb, db("db-1"), db("db-2")),
                List.of(
                        new EdgeDto("app-1", "READ", "cache-1"),
                        new EdgeDto("cache-1", "MISS", "lb-1"),
                        new EdgeDto("lb-1", "OUT", "db-1"),
                        new EdgeDto("lb-1", "OUT", "db-2")
                ),
                null
        );

        SimulationResponseDto response = controller.simulate(request);

        assertEquals(0, response.result().droppedRequests());
        assertEquals(response.result().totalRequests(), response.result().completedRequests());
        // hitRatio = 1.0, поэтому все запросы завершаются на кэше и до БД не доходят
        long completedOnCache = response.result().timeline().stream()
                .mapToLong(b -> b.completedByNode().getOrDefault("cache-1", 0L))
                .sum();
        assertEquals(response.result().totalRequests(), completedOnCache);
    }

    @Test
    void rejectsUnknownNodeType() {
        SimulationRequestDto request = new SimulationRequestDto(
                "Broken", 1_000_000L, 100.0, 0.5, 1_000_000L, 1L,
                "app-1",
                List.of(new NodeDto("queue", "app-1", 1, 1, 1_000L, null, null, null, null)),
                List.of(),
                null
        );

        assertThrows(IllegalArgumentException.class, () -> controller.simulate(request));
    }

    @Test
    void rejectsMissingRequiredField() {
        SimulationRequestDto request = new SimulationRequestDto(
                "Broken", 1_000_000L, 100.0, 0.5, 1_000_000L, 1L,
                "app-1",
                List.of(new NodeDto("db", "db-1", 10, 100, null, false, null, null, null)),
                List.of(),
                null
        );

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> controller.simulate(request));
        assertTrue(error.getMessage().contains("baseProcessingTimeUs"));
    }

    @Test
    void rejectsNullNodes() {
        SimulationRequestDto request = new SimulationRequestDto(
                "Broken", 1_000_000L, 100.0, 0.5, 1_000_000L, 1L,
                "app-1", null, List.of(), null
        );

        assertThrows(IllegalArgumentException.class, () -> controller.simulate(request));
    }
}
