package ru.grioo.sysDesignGame.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.grioo.sysDesignGame.domain.AppServerConfig;
import ru.grioo.sysDesignGame.domain.CacheConfig;
import ru.grioo.sysDesignGame.domain.DatabaseConfig;
import ru.grioo.sysDesignGame.domain.Edge;
import ru.grioo.sysDesignGame.domain.Evaluation;
import ru.grioo.sysDesignGame.domain.LevelConfig;
import ru.grioo.sysDesignGame.domain.LoadBalancerConfig;
import ru.grioo.sysDesignGame.domain.NodeConfig;
import ru.grioo.sysDesignGame.domain.ScenarioEvaluator;
import ru.grioo.sysDesignGame.domain.SimulationResult;
import ru.grioo.sysDesignGame.domain.Topology;
import ru.grioo.sysDesignGame.simulation.SimulationEngine;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * HTTP-фасад движка симуляции.
 *
 * <p>Контроллер тонкий: превращает JSON-DTO в доменные объекты, запускает движок
 * и, если задана цель, оценивает результат. Вся логика симуляции остаётся в движке,
 * поэтому API легко тестировать и менять без риска сломать расчёты.
 */
@RestController
@RequestMapping("/api/simulations")
public class SimulationController {

    private final SimulationEngine engine;

    public SimulationController(SimulationEngine engine) {
        this.engine = engine;
    }

    /**
     * Запускает симуляцию по описанию из запроса.
     *
     * @param request уровень, топология и необязательная цель
     * @return метрики прогона и оценка (если цель задана)
     * @throws IllegalArgumentException при некорректных данных запроса (превращается в HTTP 400)
     */
    @PostMapping
    public SimulationResponseDto simulate(@RequestBody SimulationRequestDto request) {
        if (request == null) {
            throw new IllegalArgumentException("request body must not be null");
        }
        if (request.nodes() == null || request.nodes().isEmpty()) {
            throw new IllegalArgumentException("nodes must not be null or empty");
        }
        if (request.edges() == null) {
            throw new IllegalArgumentException("edges must not be null");
        }

        LevelConfig level = new LevelConfig(
                request.name(),
                request.durationUs(),
                request.rps(),
                request.readRatio(),
                request.bucketSizeUs(),
                request.seed()
        );
        List<NodeConfig> nodeConfigs = request.nodes().stream().map(this::toNodeConfig).toList();
        List<Edge> edges = request.edges().stream().map(this::toEdge).toList();
        Topology topology = new Topology(request.entryNodeId(), nodeConfigs, edges);

        SimulationResult result = engine.run(level, topology);
        Evaluation evaluation = request.objective() == null
                ? null
                : ScenarioEvaluator.evaluate(result, request.objective());

        return new SimulationResponseDto(result, evaluation);
    }

    /**
     * Преобразует ошибки валидации в HTTP 400 с текстом причины.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException e) {
        String message = e.getMessage() == null ? "invalid request" : e.getMessage();
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }

    /**
     * Создаёт конфигурацию узла по полю type.
     */
    private NodeConfig toNodeConfig(NodeDto node) {
        if (node == null) {
            throw new IllegalArgumentException("nodes must not contain null elements");
        }
        String type = node.type() == null ? "" : node.type().trim().toLowerCase(Locale.ROOT);
        return switch (type) {
            case "app" -> new AppServerConfig(
                    node.id(),
                    require(node.maxConcurrency(), "maxConcurrency", node.id()),
                    require(node.maxQueueSize(), "maxQueueSize", node.id()),
                    require(node.baseProcessingTimeUs(), "baseProcessingTimeUs", node.id())
            );
            case "db" -> new DatabaseConfig(
                    node.id(),
                    require(node.maxConcurrency(), "maxConcurrency", node.id()),
                    require(node.maxQueueSize(), "maxQueueSize", node.id()),
                    require(node.baseProcessingTimeUs(), "baseProcessingTimeUs", node.id()),
                    Boolean.TRUE.equals(node.indexed())
            );
            case "cache" -> new CacheConfig(
                    node.id(),
                    require(node.maxConcurrency(), "maxConcurrency", node.id()),
                    require(node.maxQueueSize(), "maxQueueSize", node.id()),
                    require(node.hitRatio(), "hitRatio", node.id()),
                    require(node.hitProcessingTimeUs(), "hitProcessingTimeUs", node.id()),
                    require(node.missProcessingTimeUs(), "missProcessingTimeUs", node.id())
            );
            case "lb" -> new LoadBalancerConfig(
                    node.id(),
                    require(node.maxConcurrency(), "maxConcurrency", node.id()),
                    require(node.maxQueueSize(), "maxQueueSize", node.id()),
                    node.baseProcessingTimeUs() == null ? 0L : node.baseProcessingTimeUs()
            );
            default -> throw new IllegalArgumentException(
                    "Unknown node type '" + node.type() + "' for node '" + node.id() + "'");
        };
    }

    /**
     * Создаёт ребро; отсутствующий порт означает OUT.
     */
    private Edge toEdge(EdgeDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("edges must not contain null elements");
        }
        return dto.fromPort() == null
                ? new Edge(dto.from(), dto.to())
                : new Edge(dto.from(), dto.fromPort(), dto.to());
    }

    private static <T> T require(T value, String field, String nodeId) {
        if (value == null) {
            throw new IllegalArgumentException(
                    "Field '" + field + "' is required for node '" + nodeId + "'");
        }
        return value;
    }
}
