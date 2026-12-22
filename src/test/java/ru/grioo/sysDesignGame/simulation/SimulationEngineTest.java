package ru.grioo.sysDesignGame.simulation;

import org.junit.jupiter.api.Test;
import ru.grioo.sysDesignGame.domain.AppServerConfig;
import ru.grioo.sysDesignGame.domain.DatabaseConfig;
import ru.grioo.sysDesignGame.domain.LevelConfig;
import ru.grioo.sysDesignGame.domain.SimulationResult;

import static org.junit.jupiter.api.Assertions.*;

class SimulationEngineTest {

    private final SimulationEngine engine = new SimulationEngine();

    @Test
    void underLoad_completesAllRequestsWithoutDrops() {
        LevelConfig level = new LevelConfig(
                "Light load",
                10_000_000L, // 10 sec
                100.0,       // 100 RPS
                0.8,
                1_000_000L,  // 1 sec bucket
                42L
        );
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L); // 2 ms
        DatabaseConfig db = new DatabaseConfig("db-1", 10, 100, 5_000L, false); // 5 ms

        SimulationResult result = engine.run(level, app, db);

        assertTrue(result.totalRequests() > 0);
        assertEquals(0, result.droppedRequests());
        assertEquals(result.totalRequests(), result.completedRequests() + result.droppedRequests());
        assertEquals(10, result.timeline().size());
        assertTrue(result.p50LatencyMs() >= 7.0); // минимум 2ms app + 5ms db
        assertTrue(result.p99LatencyMs() >= result.p50LatencyMs());
    }

    @Test
    void underOverload_dropsRequestsAndKeepsInvariant() {
        LevelConfig level = new LevelConfig(
                "Heavy overload",
                5_000_000L,  // 5 sec
                2_000.0,     // 2000 RPS
                0.8,
                1_000_000L,
                42L
        );
        AppServerConfig app = new AppServerConfig("app-1", 20, 200, 1_000L);
        DatabaseConfig db = new DatabaseConfig("db-1", 2, 10, 10_000L, false); // узкое горлышко: ~200 RPS

        SimulationResult result = engine.run(level, app, db);
        System.out.printf("total=%d, completed=%d, dropped=%d | p50=%.2fms, p95=%.2fms, p99=%.2fms%n",
                result.totalRequests(), result.completedRequests(), result.droppedRequests(),
                result.p50LatencyMs(), result.p95LatencyMs(), result.p99LatencyMs());

        for (var b : result.timeline()) {
            System.out.printf("[%ds-%ds] completed=%d, dropped=%d, avgLat=%.2fms, maxQueue=%d%n",
                    b.startUs() / 1_000_000, b.endUs() / 1_000_000,
                    b.completed(), b.dropped(), b.avgLatencyMs(), b.maxQueueDepth());
        }

        assertTrue(result.totalRequests() > 0);
        assertTrue(result.droppedRequests() > 0, "Expected drops under overload");
        assertTrue(result.completedRequests() > 0);
        assertEquals(result.totalRequests(), result.completedRequests() + result.droppedRequests());
        assertTrue(result.p99LatencyMs() >= result.p50LatencyMs());
    }

    @Test
    void sameSeed_producesIdenticalResult() {
        LevelConfig level = new LevelConfig("Determinism", 5_000_000L, 500.0, 0.7, 1_000_000L, 12345L);
        AppServerConfig app = new AppServerConfig("app-1", 4, 50, 2_000L);
        DatabaseConfig db = new DatabaseConfig("db-1", 4, 50, 4_000L, true);

        SimulationResult first = engine.run(level, app, db);
        SimulationResult second = engine.run(level, app, db);

        assertEquals(first, second);
    }

    @Test
    void indexedDatabase_reducesLatencyOnReadHeavyWorkload() {
        LevelConfig level = new LevelConfig("Read heavy", 5_000_000L, 200.0, 0.9, 1_000_000L, 777L);
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L);
        DatabaseConfig noIndex = new DatabaseConfig("db-1", 10, 100, 10_000L, false);
        DatabaseConfig withIndex = new DatabaseConfig("db-1", 10, 100, 10_000L, true);

        SimulationResult resNoIndex = engine.run(level, app, noIndex);
        SimulationResult resWithIndex = engine.run(level, app, withIndex);

        assertTrue(resWithIndex.p50LatencyMs() < resNoIndex.p50LatencyMs());
    }
}