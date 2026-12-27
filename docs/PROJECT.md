# Project record

## Objective

Builds the graph of packages and JPMS modules from compiled classes, finds cycles and computes coupling metrics for each package.

## Scope

In scope: the public `PackageGraph` and `PackageGraphBuilder` API for package dependency graphs from a directory or JAR, `CycleFinder` and `PackageGraph.cycles()` cycle detection, `PackageMetrics` coupling and instability, `ModuleGraph` and `ModuleGraphBuilder` for `module-info.class` reads (`requires`, `exports`, `opens`) and `unusedExports()`, deterministic DOT/Mermaid/JSON serialization, and the `Cli` jar with `text`, `dot`, `mermaid`, `json`, `--fail-on-cycles` and `--include-jdk`.

Out of scope: reading source code, a graphical interface, class-level graphs, network or remote services, and uploading artifacts to a registry. The public project is generic; tests use no network and no remote service.

## Timeline

| Date | Event                                                 |
| ---- | ----------------------------------------------------- |
| 2026 | Repository created from the factory utility template. |

## Effort metrics

Measured values only; a value that has not been measured stays "pending measurement".

| Metric                  | Value               |
| ----------------------- | ------------------- |
| Tokens (input / output) | 2432627 / 126924    |
| Hours (human)           | pending measurement |
| Cost (USD)              | 0.1827              |
