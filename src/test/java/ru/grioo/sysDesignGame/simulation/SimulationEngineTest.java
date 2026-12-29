package ru.grioo.sysDesignGame.simulation;

import org.junit.jupiter.api.Test;
import ru.grioo.sysDesignGame.domain.AppServerConfig;
import ru.grioo.sysDesignGame.domain.CacheConfig;
import ru.grioo.sysDesignGame.domain.DatabaseConfig;
import ru.grioo.sysDesignGame.domain.DropReason;
import ru.grioo.sysDesignGame.domain.Edge;
import ru.grioo.sysDesignGame.domain.LevelConfig;
import ru.grioo.sysDesignGame.domain.LoadBalancerConfig;
import ru.grioo.sysDesignGame.domain.SimulationResult;
import ru.grioo.sysDesignGame.domain.TimeBucket;
import ru.grioo.sysDesignGame.domain.Topology;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SimulationEngineTest {

    private final SimulationEngine engine = new SimulationEngine();

    private static LevelConfig level(String name, long durationUs, double rps, double readRatio, long seed) {
        return new LevelConfig(name, durationUs, rps, readRatio, 1_000_000L, seed);
    }

    /** Сумма завершений по всем бакетам таймлайна. */
    private static long sumCompleted(SimulationResult result) {
        return result.timeline().stream().mapToLong(TimeBucket::completed).sum();
    }

    /** Сумма потерь по всем бакетам таймлайна. */
    private static long sumDropped(SimulationResult result) {
        return result.timeline().stream().mapToLong(TimeBucket::dropped).sum();
    }

    /** Суммарное число завершений на конкретном узле по таймлайну. */
    private static long completedOnNode(SimulationResult result, String nodeId) {
        return result.timeline().stream()
                .mapToLong(b -> b.completedByNode().getOrDefault(nodeId, 0L))
                .sum();
    }

    @Test
    void linearTopology_completesAllRequestsUnderLightLoad() {
        LevelConfig level = level("Light load", 10_000_000L, 100.0, 0.8, 42L);
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L);
        DatabaseConfig db = new DatabaseConfig("db-1", 10, 100, 5_000L, false);
        Topology topology = new Topology("app-1", List.of(app, db), List.of(new Edge("app-1", "db-1")));

        SimulationResult result = engine.run(level, topology);

        assertTrue(result.totalRequests() > 0);
        assertEquals(0, result.droppedRequests());
        assertEquals(result.totalRequests(), result.completedRequests());
        assertEquals(10, result.timeline().size());
        assertEquals(result.completedRequests(), sumCompleted(result));
        assertEquals(result.droppedRequests(), sumDropped(result));
        assertEquals(0L, result.dropsByReason().get(DropReason.QUEUE_FULL));
        assertEquals(0L, result.dropsByReason().get(DropReason.NO_ROUTE));
        assertTrue(result.p50LatencyMs() >= 7.0, "Expected at least 2ms app + 5ms db");
        assertTrue(result.p99LatencyMs() >= result.p50LatencyMs());
    }

    @Test
    void overload_dropsRequestsAtBottleneckAndKeepsInvariants() {
        LevelConfig level = level("Heavy overload", 5_000_000L, 2_000.0, 0.8, 42L);
        AppServerConfig app = new AppServerConfig("app-1", 20, 200, 1_000L);
        DatabaseConfig db = new DatabaseConfig("db-1", 2, 10, 10_000L, false);
        Topology topology = new Topology("app-1", List.of(app, db), List.of(new Edge("app-1", "db-1")));

        SimulationResult result = engine.run(level, topology);

        assertTrue(result.totalRequests() > 0);
        assertTrue(result.droppedRequests() > 0, "Expected drops under overload");
        assertTrue(result.completedRequests() > 0);
        assertEquals(result.totalRequests(), result.completedRequests() + result.droppedRequests());
        assertEquals(result.completedRequests(), sumCompleted(result));
        assertEquals(result.droppedRequests(), sumDropped(result));
        assertEquals(result.droppedRequests(), result.dropsByReason().get(DropReason.QUEUE_FULL));
        assertEquals(0L, result.dropsByReason().get(DropReason.NO_ROUTE));
        assertTrue(result.p99LatencyMs() >= result.p50LatencyMs());

        long droppedOnDb = result.timeline().stream()
                .mapToLong(b -> b.droppedByNode().getOrDefault("db-1", 0L))
                .sum();
        assertEquals(result.droppedRequests(), droppedOnDb, "All drops should happen at the bottleneck database");

        int maxDbQueue = result.timeline().stream()
                .mapToInt(b -> b.maxQueueDepthByNode().getOrDefault("db-1", 0))
                .max()
                .orElse(0);
        assertEquals(10, maxDbQueue, "Database queue should fill up to its capacity of 10");
    }

    @Test
    void sameSeed_producesIdenticalResult() {
        LevelConfig level = level("Determinism", 5_000_000L, 500.0, 0.7, 12345L);
        AppServerConfig app = new AppServerConfig("app-1", 4, 50, 2_000L);
        DatabaseConfig db = new DatabaseConfig("db-1", 4, 50, 4_000L, true);
        Topology topology = new Topology("app-1", List.of(app, db), List.of(new Edge("app-1", "db-1")));

        SimulationResult first = engine.run(level, topology);
        SimulationResult second = engine.run(level, topology);

        assertEquals(first, second);
    }

    @Test
    void indexedDatabase_reducesLatencyOnReadHeavyWorkload() {
        LevelConfig level = level("Read heavy", 5_000_000L, 200.0, 0.9, 777L);
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L);
        DatabaseConfig noIndex = new DatabaseConfig("db-1", 10, 100, 10_000L, false);
        DatabaseConfig withIndex = new DatabaseConfig("db-1", 10, 100, 10_000L, true);

        Topology withoutIndex = new Topology("app-1", List.of(app, noIndex), List.of(new Edge("app-1", "db-1")));
        Topology withIndexTopology = new Topology("app-1", List.of(app, withIndex), List.of(new Edge("app-1", "db-1")));

        SimulationResult resNoIndex = engine.run(level, withoutIndex);
        SimulationResult resWithIndex = engine.run(level, withIndexTopology);

        assertTrue(resWithIndex.p50LatencyMs() < resNoIndex.p50LatencyMs());
    }

    @Test
    void branchingTopology_routesReadsAndWritesByPort() {
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L);
        AppServerConfig cache = new AppServerConfig("cache-1", 10, 100, 1_000L);
        DatabaseConfig db = new DatabaseConfig("db-1", 10, 100, 5_000L, false);
        Topology topology = new Topology(
                "app-1",
                List.of(app, cache, db),
                List.of(
                        new Edge("app-1", "READ", "cache-1"),
                        new Edge("app-1", "WRITE", "db-1")
                )
        );

        SimulationResult reads = engine.run(level("Reads", 5_000_000L, 200.0, 1.0, 42L), topology);
        SimulationResult writes = engine.run(level("Writes", 5_000_000L, 200.0, 0.0, 42L), topology);

        assertTrue(reads.totalRequests() > 0);
        assertTrue(writes.totalRequests() > 0);
        assertEquals(0, reads.droppedRequests());
        assertEquals(0, writes.droppedRequests());
        assertTrue(reads.p50LatencyMs() >= 3.0 && reads.p50LatencyMs() < 4.0,
                "Reads should go app -> cache (2ms + 1ms), got " + reads.p50LatencyMs());
        assertTrue(writes.p50LatencyMs() >= 7.0 && writes.p50LatencyMs() < 8.0,
                "Writes should go app -> db (2ms + 5ms), got " + writes.p50LatencyMs());
        assertEquals(reads.totalRequests(), completedOnNode(reads, "cache-1"));
        assertEquals(writes.totalRequests(), completedOnNode(writes, "db-1"));
    }

    @Test
    void terminalNode_completesRequestsWithoutOutgoingEdges() {
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L);
        Topology topology = new Topology("app-1", List.of(app), List.of());

        SimulationResult result = engine.run(level("Terminal", 5_000_000L, 100.0, 0.5, 42L), topology);

        assertTrue(result.totalRequests() > 0);
        assertEquals(0, result.droppedRequests());
        assertEquals(result.totalRequests(), result.completedRequests());
        assertEquals(2.0, result.p50LatencyMs(), 0.001);
    }

    @Test
    void unroutableRequest_isDroppedWithNoRouteReason() {
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L);
        DatabaseConfig db = new DatabaseConfig("db-1", 10, 100, 5_000L, false);
        Topology topology = new Topology(
                "app-1",
                List.of(app, db),
                List.of(new Edge("app-1", "READ", "db-1"))
        );

        SimulationResult result = engine.run(level("Writes only", 5_000_000L, 100.0, 0.0, 42L), topology);

        assertTrue(result.totalRequests() > 0);
        assertEquals(0, result.completedRequests());
        assertEquals(result.totalRequests(), result.droppedRequests());
        assertEquals(result.droppedRequests(), result.dropsByReason().get(DropReason.NO_ROUTE));
        assertEquals(0L, result.dropsByReason().get(DropReason.QUEUE_FULL));
    }

    @Test
    void cacheHit_completesAtCacheWithoutReachingDatabase() {
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L);
        CacheConfig cache = new CacheConfig("cache-1", 10, 100, 1.0, 1_000L, 3_000L);
        DatabaseConfig db = new DatabaseConfig("db-1", 10, 100, 5_000L, false);
        Topology topology = new Topology(
                "app-1",
                List.of(app, cache, db),
                List.of(
                        new Edge("app-1", "READ", "cache-1"),
                        new Edge("cache-1", CacheConfig.MISS_PORT, "db-1")
                )
        );

        SimulationResult result = engine.run(level("All hits", 5_000_000L, 200.0, 1.0, 42L), topology);

        assertTrue(result.totalRequests() > 0);
        assertEquals(0, result.droppedRequests());
        assertEquals(result.totalRequests(), result.completedRequests());
        assertEquals(result.totalRequests(), completedOnNode(result, "cache-1"));
        assertEquals(0L, completedOnNode(result, "db-1"));
        // 2ms app + 1ms cache hit, запрос завершается на кэше
        assertTrue(result.p50LatencyMs() >= 3.0 && result.p50LatencyMs() < 4.0,
                "Expected ~3ms, got " + result.p50LatencyMs());
    }

    @Test
    void cacheMiss_goesToMissPortAndDatabase() {
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L);
        CacheConfig cache = new CacheConfig("cache-1", 10, 100, 0.0, 1_000L, 3_000L);
        DatabaseConfig db = new DatabaseConfig("db-1", 10, 100, 5_000L, false);
        Topology topology = new Topology(
                "app-1",
                List.of(app, cache, db),
                List.of(
                        new Edge("app-1", "READ", "cache-1"),
                        new Edge("cache-1", CacheConfig.MISS_PORT, "db-1")
                )
        );

        SimulationResult result = engine.run(level("All misses", 5_000_000L, 200.0, 1.0, 42L), topology);

        assertTrue(result.totalRequests() > 0);
        assertEquals(0, result.droppedRequests());
        assertEquals(result.totalRequests(), result.completedRequests());
        assertEquals(result.totalRequests(), completedOnNode(result, "db-1"));
        assertEquals(0L, completedOnNode(result, "cache-1"));
        // 2ms app + 3ms cache miss + 5ms db
        assertTrue(result.p50LatencyMs() >= 10.0 && result.p50LatencyMs() < 11.0,
                "Expected ~10ms, got " + result.p50LatencyMs());
    }

    @Test
    void loadBalancer_distributesRequestsRoundRobinBetweenReplicas() {
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L);
        LoadBalancerConfig lb = new LoadBalancerConfig("lb-1", 100, 100, 0L);
        DatabaseConfig db1 = new DatabaseConfig("db-1", 10, 100, 5_000L, false);
        DatabaseConfig db2 = new DatabaseConfig("db-2", 10, 100, 5_000L, false);
        Topology topology = new Topology(
                "app-1",
                List.of(app, lb, db1, db2),
                List.of(
                        new Edge("app-1", "READ", "lb-1"),
                        new Edge("lb-1", "OUT", "db-1"),
                        new Edge("lb-1", "OUT", "db-2")
                )
        );

        SimulationResult result = engine.run(level("Replicas", 5_000_000L, 200.0, 1.0, 42L), topology);

        assertTrue(result.totalRequests() > 0);
        assertEquals(0, result.droppedRequests());
        long onDb1 = completedOnNode(result, "db-1");
        long onDb2 = completedOnNode(result, "db-2");
        assertEquals(result.totalRequests(), onDb1 + onDb2);
        assertTrue(Math.abs(onDb1 - onDb2) <= 1,
                "Round-robin should split traffic evenly, got db-1=" + onDb1 + ", db-2=" + onDb2);
    }

    @Test
    void zeroQueueSize_dropsImmediatelyWhenWorkersAreBusy() {
        LevelConfig level = level("No buffering", 2_000_000L, 200.0, 0.5, 42L);
        AppServerConfig app = new AppServerConfig("app-1", 1, 0, 100_000L); // 100ms на запрос
        Topology topology = new Topology("app-1", List.of(app), List.of());

        SimulationResult result = engine.run(level, topology);

        assertTrue(result.totalRequests() > 0);
        assertTrue(result.droppedRequests() > 0, "Without a queue, excess requests must be dropped");
        assertEquals(result.droppedRequests(), result.dropsByReason().get(DropReason.QUEUE_FULL));
        int maxQueue = result.timeline().stream()
                .mapToInt(TimeBucket::maxQueueDepth)
                .max()
                .orElse(0);
        assertEquals(0, maxQueue, "Queue must stay empty when maxQueueSize is 0");
    }

    @Test
    void run_rejectsNullArguments() {
        LevelConfig level = level("Null", 1_000_000L, 100.0, 0.5, 1L);
        AppServerConfig app = new AppServerConfig("app-1", 1, 1, 1_000L);
        Topology topology = new Topology("app-1", List.of(app), List.of());

        assertThrows(NullPointerException.class, () -> engine.run(null, topology));
        assertThrows(NullPointerException.class, () -> engine.run(level, null));
    }

    @Test
    void timelineMapsAreImmutable() {
        AppServerConfig app = new AppServerConfig("app-1", 10, 100, 2_000L);
        Topology topology = new Topology("app-1", List.of(app), List.of());
        SimulationResult result = engine.run(level("Immutable", 2_000_000L, 100.0, 0.5, 1L), topology);

        TimeBucket bucket = result.timeline().get(0);
        assertThrows(UnsupportedOperationException.class,
                () -> bucket.completedByNode().put("x", 1L));
        assertThrows(UnsupportedOperationException.class,
                () -> bucket.maxQueueDepthByNode().put("x", 1));
        assertThrows(UnsupportedOperationException.class,
                () -> result.dropsByReason().put(DropReason.QUEUE_FULL, 1L));
    }
}
