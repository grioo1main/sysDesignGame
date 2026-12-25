<div align="center">

# System Design Game

**Learn system design by building it, stressing it, and watching the consequences.**

A simulation-driven game for exploring capacity, queues, bottlenecks, tail latency, and architectural trade-offs.

![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![Gradle](https://img.shields.io/badge/Build-Gradle-02303A?logo=gradle&logoColor=white)
![Simulation](https://img.shields.io/badge/Engine-Discrete--Event-blue)

</div>

---

## The Idea

System design is rarely about finding one perfect diagram. It is about understanding constraints, making trade-offs, and predicting what happens when load, capacity, or architecture changes.

**System Design Game** turns that process into an experiment.

Instead of memorizing reference architectures, you design a system, choose its capacity limits, run realistic workloads against it, and observe the results. A decision that looks harmless on a diagram becomes visible in queue depth, dropped requests, throughput, and tail latency.

The goal is not to find a single “correct” answer. The goal is to learn how to reason about systems that must survive real pressure.

## The Gameplay Loop

1. **Build** a topology from services, routing ports, and dependencies.
2. **Tune** concurrency limits, queue sizes, processing times, and database behavior.
3. **Stress** the design with an incoming read/write workload.
4. **Observe** drops, latency percentiles, queue growth, and bottlenecks over time.
5. **Iterate** until the architecture meets its performance budget.

Every mechanism is designed to expose a trade-off:

- More concurrency can hide queueing, but consumes more resources.
- Larger queues absorb short spikes, but add waiting time and can hide overload.
- An index speeds up reads while making writes more expensive.
- Optimizing one component can simply move the bottleneck somewhere else.

## Current Capabilities

The project is currently an engine-first prototype. Its domain model and discrete-event simulation core are already in place.

| Area | Implemented behavior |
| --- | --- |
| **Topology model** | Directed graphs with an entry node, named routing ports, multiple outgoing edges, and cycle detection. Invalid nodes, self-loops, duplicate edges, and cycles are rejected. |
| **Traffic generation** | Configurable duration, request rate, read/write ratio, and deterministic seed. Requests arrive through an exponential inter-arrival process (Poisson traffic). |
| **Node runtime** | Each node has a concurrency limit, a bounded FIFO queue, and request processing time. Requests are dropped when both processing slots and queue capacity are exhausted. |
| **Application server** | Configurable worker count, queue size, and base processing latency. |
| **Database** | Supports the same capacity controls plus indexing. Indexing halves read processing time but increases write processing time by 30%. |
| **Metrics** | Total, completed, and dropped requests; p50, p95, and p99 latency; and a time-bucketed timeline with completions, drops, average latency, and maximum queue depth. |
| **Reproducibility** | The same scenario and seed always produce the same result, making experiments directly comparable. |

## Example Scenario

Consider a service receiving **2,000 RPS** for five seconds, with 80% reads and 20% writes. The application has 20 workers and 1 ms processing time, while the database has only two workers and 10 ms processing time.

The database can complete roughly **200 requests per second** at best, but traffic is arriving ten times faster. The simulation makes the result impossible to miss: queues fill, requests are dropped, and p95/p99 latency rises sharply.

This is the core feedback loop of the game: change one part of the system, run the workload again, and see whether the bottleneck moved, disappeared, or simply found a new place to hide.

## Architecture

```mermaid
flowchart LR
    W["LevelConfig<br/>duration · RPS · read ratio · seed"] --> E["SimulationEngine"]
    A["AppServerConfig"] --> E
    D["DatabaseConfig"] --> E
    E --> R["NodeRuntime<br/>workers · bounded FIFO queue"]
    E --> M["MetricsCollector<br/>latency samples · time buckets"]
    M --> O["SimulationResult<br/>percentiles · drops · timeline"]
```

The `Topology` model is a separate, validated design representation. It already supports general directed acyclic graphs with named ports; the current runner evaluates the app-server-to-database path and is ready to evolve into a general DAG execution engine.

## Project Structure

```text
src/main/java/ru/grioo/sysDesignGame/
├── domain/          # Topology, nodes, workloads, edges, and result records
├── simulation/      # Event queue, node runtimes, metrics, and simulation engine
└── SysDesignGameApplication.java

src/test/java/ru/grioo/sysDesignGame/
├── Domain/          # Topology validation and routing tests
├── simulation/      # Load, overload, determinism, and indexing tests
└── SysDesignGameApplicationTests.java
```

## Getting Started

### Requirements

- Java 21
- Gradle Wrapper (included)

### Run the tests

```bash
./gradlew test
```

### Start the application shell

```bash
./gradlew bootRun
```

The project is currently focused on the simulation core. The Spring Boot application shell starts, but the playable interface and HTTP API are still on the roadmap. Today, scenarios are exercised through the Java model and test suite.

## Design Principles

- **Trade-offs over recipes** — every component and optimization should have a visible cost.
- **Observable failure** — overload, queueing, and latency must be measurable, not hidden.
- **Reproducibility first** — seeded simulations make architectural comparisons meaningful.
- **Small, composable models** — nodes and traffic rules should compose into larger systems.
- **Engine before interface** — the simulation must be trustworthy before it is made visual.

## Roadmap

- [x] Validated topology model with ports and cycle detection
- [x] Discrete-event simulation engine
- [x] Application-server and database capacity modeling
- [x] Queueing, overload drops, and read/write workloads
- [x] Latency percentiles and time-bucketed metrics
- [x] Deterministic seeded simulations
- [ ] Connect general topology routing to the execution engine
- [ ] Add cache, load balancer, and replicated database nodes
- [ ] Define levels, objectives, and scoring
- [ ] Expose scenario execution through a REST API
- [ ] Build an interactive topology editor and metrics dashboard

## Contributing

Contributions that improve the simulation model, add meaningful system-design trade-offs, or make results easier to understand are welcome.

Please keep simulations deterministic and cover behavioral changes with tests. A new mechanism should make a system-design lesson more visible, not merely add complexity.

---

<div align="center">

**Design it. Stress it. Break it. Understand it.**

</div>
