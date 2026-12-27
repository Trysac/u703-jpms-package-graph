package io.github.trysac.jpms_package_graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackageGraphTest {

  @TempDir static Path tempDir;
  static Path compiledDir;

  @BeforeAll
  static void compileFixtures() throws IOException {
    Path sourceDir = Path.of("src/test/resources/fixtures/packages");
    compiledDir = tempDir.resolve("classes");
    FixtureCompiler.compile(sourceDir, compiledDir);
  }

  @Test
  void fromDirectoryBuildsGraphAndExcludesJdkByDefault() {
    PackageGraph graph = PackageGraph.fromDirectory(compiledDir);

    Set<String> nodes = graph.getNodes();
    assertTrue(nodes.containsAll(Set.of("a", "b", "c", "d", "e", "f", "g", "h", "i", "m")));
    // JDK packages not included
    assertFalse(nodes.contains("java"));
    assertFalse(nodes.contains("java.util"));
    assertFalse(nodes.stream().anyMatch(n -> n.startsWith("jdk.")));

    // Check edges
    assertEquals(Set.of("b"), graph.getDependencies("a"));
    assertEquals(Set.of("c"), graph.getDependencies("b"));
    assertEquals(Set.of("a"), graph.getDependencies("c"));
    assertTrue(graph.getDependencies("d").isEmpty());
    assertEquals(Set.of(), graph.getDependencies("e")); // no java.util
    assertEquals(Set.of("g", "h", "i"), graph.getDependencies("f"));
    assertTrue(graph.getDependencies("g").isEmpty());
    assertTrue(graph.getDependencies("h").isEmpty());
    assertTrue(graph.getDependencies("i").isEmpty());
    assertEquals(Set.of("f"), graph.getDependencies("m"));
  }

  @Test
  void includeJdkAddsJdkDependencies() {
    PackageGraph graph = PackageGraph.fromDirectory(compiledDir);
    PackageGraph graphWithJdk = PackageGraph.builder().includeJdk(true).fromDirectory(compiledDir);

    assertTrue(graph.getDependencies("e").isEmpty());
    assertTrue(graphWithJdk.getDependencies("e").contains("java.util"));
  }

  @Test
  void cyclesReturnExactlyOneCycleForTriangle() {
    PackageGraph graph = PackageGraph.fromDirectory(compiledDir);
    List<List<String>> cycles = graph.cycles();
    assertEquals(1, cycles.size());
    assertEquals(List.of("a", "b", "c", "a"), cycles.get(0));
  }

  @Test
  @DisplayName("coupling and instability values")
  void metricsComputesCaCeAndInstability() {
    PackageGraph graph = PackageGraph.fromDirectory(compiledDir);

    // Package f has 1 incoming dependency (from m) and 3 outgoing (g, h, i).
    PackageMetrics fMetrics = graph.metrics("f");
    assertEquals(1, fMetrics.afferentCoupling());
    assertEquals(3, fMetrics.efferentCoupling());
    assertEquals(0.75, fMetrics.instability(), 0.0001);

    PackageMetrics dMetrics = graph.metrics("d");
    assertEquals(0, dMetrics.afferentCoupling());
    assertEquals(0, dMetrics.efferentCoupling());
    assertEquals(0.0, dMetrics.instability());
  }

  @Test
  void fromJarBuildsSameGraphAsDirectory() throws IOException {
    Path jarPath = tempDir.resolve("test.jar");
    try (JarOutputStream jarOut = new JarOutputStream(Files.newOutputStream(jarPath))) {
      // Add all class files from compiledDir
      try (var stream = Files.walk(compiledDir)) {
        stream
            .filter(Files::isRegularFile)
            .filter(p -> p.toString().endsWith(".class"))
            .forEach(
                p -> {
                  try {
                    String entryName = compiledDir.relativize(p).toString().replace('\\', '/');
                    jarOut.putNextEntry(new JarEntry(entryName));
                    Files.copy(p, jarOut);
                    jarOut.closeEntry();
                  } catch (IOException e) {
                    throw new RuntimeException(e);
                  }
                });
      }
    }

    PackageGraph dirGraph = PackageGraph.fromDirectory(compiledDir);
    PackageGraph jarGraph = PackageGraph.fromJar(jarPath);
    assertEquals(dirGraph.getNodes(), jarGraph.getNodes());
    for (String node : dirGraph.getNodes()) {
      assertEquals(dirGraph.getDependencies(node), jarGraph.getDependencies(node));
    }
  }

  @Test
  @DisplayName("two runs give the same graph bytes")
  void toDotAndMermaidAreDeterministicAndSorted() {
    PackageGraph graph = PackageGraph.fromDirectory(compiledDir);
    String dot1 = graph.toDot();
    String dot2 = graph.toDot();
    assertEquals(dot1, dot2);
    // Quick check: first node line is for "a" because sorted
    assertTrue(dot1.contains("  \"a\";"));
    assertTrue(dot1.indexOf("\"a\"") < dot1.indexOf("\"b\""));

    String mermaid1 = graph.toMermaid();
    String mermaid2 = graph.toMermaid();
    assertEquals(mermaid1, mermaid2);
    assertTrue(mermaid1.contains("  p_a[a]"));
    assertTrue(mermaid1.indexOf("p_a[a]") < mermaid1.indexOf("p_b[b]"));
  }

  @Test
  void mermaidIdsAreInjectiveAndAvoidReservedWords() {
    PackageGraph graph =
        new PackageGraph(
            Set.of("a.b", "a_b", "end"), Map.of("a.b", Set.of("a_b"), "a_b", Set.of("end")));
    String mermaid = graph.toMermaid();
    assertTrue(mermaid.contains("p_a_2e_b[a.b]"));
    assertTrue(mermaid.contains("p_a_5f_b[a_b]"));
    assertTrue(mermaid.contains("p_end[end]"));
    assertTrue(mermaid.contains("p_a_2e_b --> p_a_5f_b"));
  }

  @Test
  void methodReferenceCreatesDependencyOnTargetPackage() {
    PackageGraph graph = PackageGraph.fromDirectory(compiledDir);
    assertEquals(Set.of("j"), graph.getDependencies("n"));
  }

  @Test
  void malformedClassFileThrowsIllegalArgumentException() throws IOException {
    Path badDir = tempDir.resolve("bad-classes");
    Files.createDirectories(badDir);
    Files.write(badDir.resolve("Bad.class"), new byte[] {1, 2, 3, 4});
    assertThrows(IllegalArgumentException.class, () -> PackageGraph.fromDirectory(badDir));
  }

  @Test
  void fromDirectoryWithInvalidPathThrows() {
    assertThrows(
        IllegalArgumentException.class, () -> PackageGraph.fromDirectory(Path.of("nonexistent")));
  }

  @Test
  void fromJarWithInvalidPathThrows() {
    assertThrows(
        IllegalArgumentException.class, () -> PackageGraph.fromJar(Path.of("nonexistent.jar")));
  }
}
