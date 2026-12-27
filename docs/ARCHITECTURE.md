# Architecture

## Overview

`jpms-package-graph` analyses compiled Java classes to build two views of a codebase:

1. **Package graph** – nodes are Java packages, edges represent compile-time dependencies inferred from class references (fields, method signatures, bytecode instructions).
2. **Module graph** – nodes are JPMS modules, edges are `requires` directives; exports and opens are tracked to identify unused exports.

## Components

- `PackageGraph` and `PackageGraphBuilder`: read `.class` files from directories or JARs, extract package dependencies via ASM, and provide methods for cycles, metrics, and graph serialization.
- `CycleFinder`: implements Johnson's algorithm to enumerate all elementary cycles.
- `PackageMetrics`: computes afferent/efferent coupling and instability.
- `ModuleGraph` and `ModuleGraphBuilder`: parse `module-info.class` using ASM's module visitor and compute unused exports.
- `Cli`: command-line adapter supporting text, DOT, Mermaid, and JSON output.

## Design decisions

- **ASM for bytecode analysis** – chosen because it is lightweight and directly supports module attributes; `java.lang.classfile` is not available in Java 21 standard library.
- **JDK packages excluded by default** – noise reduction; `PackageGraphBuilder.includeJdk(true)` opts in.
- **Deterministic output** – all node and edge lists are sorted before serialization to ensure reproducible graphs.
- **Immutable graph objects** – once built, graphs cannot be modified; builders handle all configuration.

## Testing strategy

- Unit tests on compiled fixtures (generated from small Java sources at test runtime).
- Property-based tests comparing cycle detection against a naive DFS enumeration.
- CLI tests including a separate-process run of the packaged JAR.
