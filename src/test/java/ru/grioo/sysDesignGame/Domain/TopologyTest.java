package ru.grioo.sysDesignGame.Domain;

import org.junit.jupiter.api.Test;
import ru.grioo.sysDesignGame.domain.*;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class TopologyTest {

    /**
     * Узел-заглушка: для проверки валидации топологии важны только id и лимиты.
     */
    private record StubNode(String id) implements NodeConfig {
        @Override public int maxConcurrency() { return 1; }
        @Override public int maxQueueSize() { return 10; }
        @Override public NodeOutcome decide(SimRequest request, Random random) { return NodeOutcome.of(1000L); }
    }

    @Test
    void validLinearTopology() {
        Topology topology = new Topology(
                "app",
                List.of(new StubNode("app"), new StubNode("db")),
                List.of(new Edge("app", "db"))
        );

        assertEquals("app", topology.getEntryNodeId());
        assertEquals("db", topology.getNode("db").id());
        assertEquals(List.of("db"), topology.nextNodes("app", "OUT"));
        assertEquals(List.of(), topology.nextNodes("db", "OUT"));
    }

    @Test
    void validBranchingWithPortsAndDiamond() {
        Topology topology = new Topology(
                "app",
                List.of(new StubNode("app"), new StubNode("cache1"), new StubNode("cache2"), new StubNode("db")),
                List.of(
                        new Edge("app", "READ", "cache1"),
                        new Edge("app", "READ", "cache2"),
                        new Edge("app", "WRITE", "db"),
                        new Edge("cache1", "MISS", "db"),
                        new Edge("cache2", "MISS", "db")
                )
        );

        assertEquals(List.of("cache1", "cache2"), topology.nextNodes("app", "READ"));
        assertEquals(List.of("db"), topology.nextNodes("app", "WRITE"));
        assertEquals(List.of("db"), topology.nextNodes("cache1", "MISS"));
        assertEquals(List.of(), topology.nextNodes("db", "OUT"));
    }

    @Test
    void rejectsEmptyNodes() {
        assertThrows(IllegalArgumentException.class,
                () -> new Topology("app", List.of(), List.of()));
    }

    @Test
    void rejectsDuplicateNodeIds() {
        assertThrows(IllegalArgumentException.class,
                () -> new Topology("app", List.of(new StubNode("app"), new StubNode("app")), List.of()));
    }

    @Test
    void rejectsUnknownEntryNode() {
        assertThrows(IllegalArgumentException.class,
                () -> new Topology("missing", List.of(new StubNode("app")), List.of()));
    }

    @Test
    void rejectsEdgeWithUnknownNode() {
        assertThrows(IllegalArgumentException.class,
                () -> new Topology("app", List.of(new StubNode("app")), List.of(new Edge("app", "db"))));
    }

    @Test
    void rejectsSelfLoop() {
        assertThrows(IllegalArgumentException.class,
                () -> new Topology("app", List.of(new StubNode("app")), List.of(new Edge("app", "app"))));
    }

    @Test
    void rejectsDuplicateEdge() {
        assertThrows(IllegalArgumentException.class,
                () -> new Topology(
                        "app",
                        List.of(new StubNode("app"), new StubNode("db")),
                        List.of(new Edge("app", "OUT", "db"), new Edge("app", "OUT", "db"))
                ));
    }

    @Test
    void rejectsCycle() {
        assertThrows(IllegalArgumentException.class,
                () -> new Topology(
                        "a",
                        List.of(new StubNode("a"), new StubNode("b"), new StubNode("c")),
                        List.of(new Edge("a", "b"), new Edge("b", "c"), new Edge("c", "a"))
                ));
    }

    @Test
    void rejectsNodeUnreachableFromEntry() {
        assertThrows(IllegalArgumentException.class,
                () -> new Topology(
                        "a",
                        List.of(new StubNode("a"), new StubNode("b"), new StubNode("orphan")),
                        List.of(new Edge("a", "b"))
                ));
    }

    @Test
    void reportsWhetherNodeHasOutgoingEdges() {
        Topology topology = new Topology(
                "app",
                List.of(new StubNode("app"), new StubNode("db")),
                List.of(new Edge("app", "db"))
        );

        assertTrue(topology.hasOutgoingEdges("app"));
        assertFalse(topology.hasOutgoingEdges("db"));
        assertThrows(IllegalArgumentException.class, () -> topology.hasOutgoingEdges("ghost"));
    }

    @Test
    void rejectsUnknownNodeInNextNodes() {
        Topology topology = new Topology("app", List.of(new StubNode("app")), List.of());
        assertThrows(IllegalArgumentException.class, () -> topology.nextNodes("ghost", "OUT"));
    }
}
