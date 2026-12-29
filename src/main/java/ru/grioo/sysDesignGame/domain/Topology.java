package ru.grioo.sysDesignGame.domain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Topology {

    private enum State {
        UNVISITED,
        VISITING,
        VISITED
    }

    private final String entryNodeId;
    private final Map<String, NodeConfig> nodes;
    private final Map<String, Map<String, List<String>>> adjacency;

    public String getEntryNodeId() {
        return entryNodeId;
    }

    public NodeConfig getNode(String nodeId) {
        NodeConfig node = nodes.get(nodeId);
        if (node == null) {
            throw new IllegalArgumentException("Node " + nodeId + " not found");
        }
        return node;
    }
    public Map<String, NodeConfig> getNodes() {
        return nodes;
    }

    public boolean hasOutgoingEdges(String nodeId) {
        Map<String, List<String>> ports = adjacencyFor(nodeId);
        return !ports.isEmpty();
    }

    public List<String> nextNodes(String nodeId, String port) {
        if (nodeId == null || nodeId.isBlank()) {
            throw new IllegalArgumentException("nodeId must not be null or blank");
        }
        if (port == null || port.isBlank()) {
            throw new IllegalArgumentException("port must not be null or blank");
        }
        return adjacencyFor(nodeId).getOrDefault(port, List.of());
    }

    private Map<String, List<String>> adjacencyFor(String nodeId) {
        if (nodeId == null || nodeId.isBlank()) {
            throw new IllegalArgumentException("nodeId must not be null or blank");
        }
        Map<String, List<String>> ports = adjacency.get(nodeId);
        if (ports == null) {
            throw new IllegalArgumentException("node '" + nodeId + "' not found");
        }
        return ports;
    }


    public Topology(String entryNodeId, List<NodeConfig> nodes, List<Edge> edges) {
        if (nodes == null || nodes.isEmpty()) {
            throw new IllegalArgumentException("nodes must not be null or empty");
        }

        Map<String, NodeConfig> nodeMap = new LinkedHashMap<>();
        for (NodeConfig node : nodes) {
            if (node == null) {
                throw new IllegalArgumentException("nodes must not contain null elements");
            }
            String id = node.id();
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("node id must not be null or blank");
            }
            if (nodeMap.putIfAbsent(id, node) != null) {
                throw new IllegalArgumentException("Duplicate node id: " + id);
            }
        }

        if (entryNodeId == null || entryNodeId.isBlank()) {
            throw new IllegalArgumentException("entryNodeId must not be null or blank");
        }
        if (!nodeMap.containsKey(entryNodeId)) {
            throw new IllegalArgumentException("entryNodeId '" + entryNodeId + "' does not exist in nodes");
        }

        if (edges == null) {
            throw new IllegalArgumentException("edges must not be null");
        }

        Map<String, Map<String, List<String>>> adjacencyMap = new LinkedHashMap<>();
        for (String id : nodeMap.keySet()) {
            adjacencyMap.put(id, new LinkedHashMap<>());
        }

        Set<List<String>> seenEdges = new HashSet<>();
        for (Edge edge : edges) {
            if (edge == null) {
                throw new IllegalArgumentException("edges must not contain null elements");
            }
            if (!nodeMap.containsKey(edge.from())) {
                throw new IllegalArgumentException("Edge source node '" + edge.from() + "' does not exist in nodes");
            }
            if (!nodeMap.containsKey(edge.to())) {
                throw new IllegalArgumentException("Edge target node '" + edge.to() + "' does not exist in nodes");
            }
            if (edge.from().equals(edge.to())) {
                throw new IllegalArgumentException("Self-loop is not allowed on node '" + edge.from() + "'");
            }
            if (!seenEdges.add(List.of(edge.from(), edge.fromPort(), edge.to()))) {
                throw new IllegalArgumentException("Duplicate edge: " + edge);
            }
            adjacencyMap.get(edge.from())
                    .computeIfAbsent(edge.fromPort(), port -> new ArrayList<>())
                    .add(edge.to());
        }

        detectCycles(adjacencyMap);
        validateReachability(entryNodeId, nodeMap.keySet(), adjacencyMap);

        Map<String, Map<String, List<String>>> immutableAdjacency = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, List<String>>> nodeEntry : adjacencyMap.entrySet()) {
            Map<String, List<String>> ports = new LinkedHashMap<>();
            for (Map.Entry<String, List<String>> portEntry : nodeEntry.getValue().entrySet()) {
                ports.put(portEntry.getKey(), List.copyOf(portEntry.getValue()));
            }
            immutableAdjacency.put(nodeEntry.getKey(), Collections.unmodifiableMap(ports));
        }

        this.entryNodeId = entryNodeId;
        this.nodes = Collections.unmodifiableMap(nodeMap);
        this.adjacency = Collections.unmodifiableMap(immutableAdjacency);
    }

    /**
     * Проверяет, что каждый узел достижим из входного. Узел, до которого нельзя дойти
     * ни по одному порту, — почти всегда ошибка в схеме: он молча никогда не получит запросов
     * и не повлияет на результат, но будет вводить игрока в заблуждение.
     */
    private static void validateReachability(String entryNodeId,
                                             Set<String> nodeIds,
                                             Map<String, Map<String, List<String>>> adjacency) {
        Set<String> reachable = new HashSet<>();
        Deque<String> stack = new ArrayDeque<>();
        stack.push(entryNodeId);
        while (!stack.isEmpty()) {
            String node = stack.pop();
            if (!reachable.add(node)) {
                continue;
            }
            for (List<String> targets : adjacency.get(node).values()) {
                for (String target : targets) {
                    if (!reachable.contains(target)) {
                        stack.push(target);
                    }
                }
            }
        }

        List<String> unreachable = new ArrayList<>();
        for (String id : nodeIds) {
            if (!reachable.contains(id)) {
                unreachable.add(id);
            }
        }
        if (!unreachable.isEmpty()) {
            throw new IllegalArgumentException(
                    "Unreachable nodes from entry '" + entryNodeId + "': " + unreachable);
        }
    }

    private static void detectCycles(Map<String, Map<String, List<String>>> adjacency) {
        Map<String, State> states = new HashMap<>();
        for (String node : adjacency.keySet()) {
            states.put(node, State.UNVISITED);
        }
        Deque<String> path = new ArrayDeque<>();
        for (String node : adjacency.keySet()) {
            if (states.get(node) == State.UNVISITED) {
                dfs(node, adjacency, states, path);
            }
        }
    }

    private static void dfs(String node,
                            Map<String, Map<String, List<String>>> adjacency,
                            Map<String, State> states,
                            Deque<String> path) {
        states.put(node, State.VISITING);
        path.addLast(node);

        for (List<String> targets : adjacency.get(node).values()) {
            for (String target : targets) {
                State targetState = states.get(target);
                if (targetState == State.VISITING) {
                    throw new IllegalArgumentException("Cycle detected: " + formatCycle(path, target));
                }
                if (targetState == State.UNVISITED) {
                    dfs(target, adjacency, states, path);
                }
            }
        }

        path.removeLast();
        states.put(node, State.VISITED);
    }

    private static String formatCycle(Deque<String> path, String repeated) {
        StringBuilder cycle = new StringBuilder();
        boolean inCycle = false;
        for (String node : path) {
            if (node.equals(repeated)) {
                inCycle = true;
            }
            if (inCycle) {
                if (!cycle.isEmpty()) {
                    cycle.append(" -> ");
                }
                cycle.append(node);
            }
        }
        cycle.append(" -> ").append(repeated);
        return cycle.toString();
    }
}
