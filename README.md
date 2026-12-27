# jpms-package-graph

A package cycle is easy to add and hard to see in a code review. This tool reads compiled classes and module descriptors, draws the dependency graph, lists the cycles and measures how unstable each package is.

## Installation

This package is not published to Maven Central. Install it from the repository:

```bash
git clone https://github.com/Trysac/u703-jpms-package-graph.git
cd u703-jpms-package-graph
mvn install
```

## Usage

### Command-line

Build the project, then run:

```bash
java -jar target/jpms-package-graph-0.1.0.jar path/to/classes --format text
```

Options:
- `--format text|dot|mermaid|json` (default: `text`)
- `--fail-on-cycles` exits `1` when `graph.cycles()` is not empty
- `--include-jdk` includes dependencies on `java.*` and `jdk.*` packages

The input must be a directory or a `.jar` file. Exit codes: `0` on success; `1` when `--fail-on-cycles` is set and cycles exist; `2` for missing or extra arguments, invalid path, missing input, input that is neither a directory nor a `.jar`, unknown format, or a parse/read error. Usage and error messages go to stderr.

### Java API

```java
import io.github.trysac.jpms_package_graph.PackageGraph;
import io.github.trysac.jpms_package_graph.PackageMetrics;
import java.nio.file.Path;

PackageGraph graph = PackageGraph.fromDirectory(Path.of("classes"));
for (var cycle : graph.cycles()) System.out.println(cycle);
PackageMetrics m = graph.metrics("a");
System.out.println(m.afferentCoupling() + " " + m.efferentCoupling() + " " + m.instability());
System.out.println(graph.toDot());
```

Public API summary:

- `PackageGraph.fromDirectory(Path)` and `PackageGraph.fromJar(Path)` read `.class` files recursively from a directory or from JAR entries ending in `.class`; `module-info.class` is excluded from the package graph. Nodes are package names; dependencies are inferred from superclasses, interfaces, field types, method signatures and method bytecode references. Classes in the default package are ignored. `PackageGraph.builder().includeJdk(true)` includes `java.*` and `jdk.*` dependencies; they are excluded by default. Invalid, unreadable or unparsable input throws `IllegalArgumentException`.
- `PackageGraph.getNodes()`, `getDependencies(String)`, `getDependents(String)`, `cycles()`, `metrics(String)`, `toDot()`, `toMermaid()` and `toJson()` return immutable, sorted results. `getDependencies`, `getDependents` and `metrics` throw `NullPointerException` for a null package name; an unknown package gives an empty dependency/dependent set and zero metrics. `metrics` reports `Ca` as the number of packages depending on the package, `Ce` as the number it depends on, and `I = Ce / (Ca + Ce)` or `0.0` when both are zero. `cycles()` uses Johnson's algorithm, normalizes each cycle to start and end at its lexicographically smallest package name, and sorts cycles lexicographically. DOT, Mermaid and JSON output are deterministic because nodes and edges are sorted.
- `ModuleGraph.fromDirectory(Path)` and `ModuleGraph.fromJar(Path)` read `module-info.class` files and expose `getModuleNames()`, `getRequires(String)`, `getExports(String)`, `getOpens(String)` and `unusedExports()`. Unknown modules return empty lists. `Require` exposes `isTransitive()`, `isStatic()`, `isMandated()` and `isSynthetic()`. `Export` and `Open` expose dotted `packageName()`, `targets()` and `isQualified()`. `unusedExports()` lists exported packages that no other analysed module requires with a non-static `requires`. The same `IllegalArgumentException` applies to invalid or unreadable input.
- `CycleFinder.findCycles(Map<String, Set<String>>)` is the public cycle utility used by `PackageGraph.cycles()`; the adjacency map must not be null.
- `PackageMetrics` exposes `packageName()`, `afferentCoupling()`, `efferentCoupling()` and `instability()`.
- Limits: the tool reads compiled bytecode only. It does not read source code, has no graphical interface and does not build class-level graphs. It performs no network access. See [docs/SECURITY.md](docs/SECURITY.md) for the threat model and limits.

## How to verify

Run all tests and quality gates:

```bash
mvn test
java scripts/Check.java
```

Open `target/site/jacoco/index.html` after `mvn test` for the JaCoCo report.

## License

MIT
