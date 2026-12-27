# Testing

## Running

```sh
mvn test                  # JUnit 5 and jqwik tests, with a JaCoCo report in target/site/jacoco/
java scripts/Check.java   # every gate, as CI and the factory run it
```

## Policy

Tests use JUnit 5 assertions and jqwik `@Property` checks. Tests use temporary directories (`@TempDir`) and compile fixture sources with `FixtureCompiler` and `ToolProvider.getSystemJavaCompiler()`. Tests use no network and no remote service. CLI tests call `Cli.run` with captured stdout/stderr streams and also run the packaged JAR with `java -jar` as a separate process.

## Tiers

All tests are local. No `@Tag("conformance")` tests and no `ci/conformance-setup.sh` are present. `CliTest` builds an executable JAR from the compiled main classes and ASM classes when `target/jpms-package-graph-0.1.0.jar` is not already executable, then runs it on compiled fixture classes with `java -jar`.

## Layout

Tests live in `src/test/java/io/github/trysac/jpms_package_graph/`:

- `CliTest.java` covers text output (`Nodes:`, edges, `Cycle: a -> b -> c -> a`, `Metrics:`), deterministic DOT and Mermaid output, JSON output with `nodes` and `cycles`, `--fail-on-cycles` exit code `1`, missing input exit code `2`, unreadable input exit code `2`, and the separate `java -jar` process.
- `CycleFinderPropertyTest.java` runs jqwik `@Property(tries = 100)` on random graphs of up to 8 nodes and compares `CycleFinder.findCycles` with a naive DFS cycle enumeration.
- `ModuleGraphTest.java` generates `module-info.class` fixtures with ASM in a temporary directory (for example `mod.a`, `mod.b`, `mod.c`) and tests `ModuleGraph`.
- `FixtureCompiler.java` compiles all `.java` files under a source directory into a target directory.
- `PackageGraphTest.java` is present in the same package.

Fixtures are under `src/test/resources/fixtures/packages/`: Java sources `a`, `b`, `c`, `d`, `e`, `f`, `g`, `h`, `i`, `j`, `m` and `n`. `CliTest` compiles them with `FixtureCompiler` into a temporary `classes` directory.
