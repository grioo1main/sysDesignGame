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
| **Cache** | Probabilistic hit/miss via a seeded RNG. A hit completes the request at the cache; a miss is routed through the `MISS` port (typically to the database). |
| **Load balancer** | Almost zero processing cost; distributes requests round-robin among the targets of its `OUT` port. |
| **DAG routing** | Completed requests follow ports: explicit node outcome first, then request type (`READ`/`WRITE`), then `OUT`. Leaf nodes complete requests; missing ports are reported as `NO_ROUTE` drops. |
| **Drop reasons & node breakdown** | Drops are split into `QUEUE_FULL` and `NO_ROUTE`; timeline buckets carry per-node completions, drops and maximum queue depth. |
| **Scenarios & evaluation** | A scenario combines a level, a topology and an SLO objective (p95 budget, drop-rate budget); the evaluator reports pass/fail with concrete reasons. |
| **REST API** | `POST /api/simulations` accepts a JSON topology, level and optional objective; returns metrics and evaluation. |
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

The `Topology` model is a validated directed acyclic graph with named ports. The runner executes the whole DAG: each completed node routes the request by port (request type first, then `OUT`), multiple targets on one port are load-balanced round-robin, and leaf nodes complete the request.

## Project Structure

```text
src/main/java/ru/grioo/sysDesignGame/
├── api/             # REST controller and JSON DTOs
├── domain/          # Topology, nodes, workloads, edges, objectives, and result records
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

The simulation core and a minimal REST API are in place. The interactive topology editor and metrics dashboard are still on the roadmap.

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
- [x] Connect general topology routing to the execution engine
- [x] Add cache, load balancer, and replicated database nodes (cache + load balancer configs; replicas via topology)
- [x] Define levels, objectives, and scoring
- [x] Expose scenario execution through a REST API
- [ ] Build an interactive topology editor and metrics dashboard

## Contributing

Contributions that improve the simulation model, add meaningful system-design trade-offs, or make results easier to understand are welcome.

Please keep simulations deterministic and cover behavioral changes with tests. A new mechanism should make a system-design lesson more visible, not merely add complexity.

---

<div align="center">

**Design it. Stress it. Break it. Understand it.**

</div>
