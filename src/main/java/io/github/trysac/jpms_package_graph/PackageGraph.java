package io.github.trysac.jpms_package_graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * An immutable directed graph of Java packages, extracted from compiled class files.
 *
 * <p>Dependencies between packages are inferred from class references (superclasses, interfaces,
 * field types, method signatures and bytecode instructions). By default, dependencies on {@code
 * java.*} and {@code jdk.*} packages are excluded; use {@link PackageGraphBuilder#includeJdk} to
 * include them.
 */
public final class PackageGraph {

  private final Set<String> nodes;
  private final Map<String, Set<String>> edges;

  PackageGraph(Set<String> nodes, Map<String, Set<String>> edges) {
    this.nodes = Collections.unmodifiableSet(new TreeSet<>(nodes));
    Map<String, Set<String>> copiedEdges =
        edges.entrySet().stream()
            .collect(
                Collectors.toUnmodifiableMap(
                    Map.Entry::getKey,
                    e -> Collections.unmodifiableSet(new TreeSet<>(e.getValue()))));
    this.edges = Collections.unmodifiableMap(copiedEdges);
  }

  /**
   * Creates a graph from all class files found under the given directory (recursively).
   *
   * @param directory the root directory to scan; must exist and be a directory
   * @return a new {@link PackageGraph}
   * @throws IllegalArgumentException if the path is not a directory or is unreadable
   */
  public static PackageGraph fromDirectory(java.nio.file.Path directory) {
    return new PackageGraphBuilder().fromDirectory(directory);
  }

  /**
   * Creates a graph from all class files inside the given JAR file.
   *
   * @param jar the path to the JAR file; must exist and be a readable JAR
   * @return a new {@link PackageGraph}
   * @throws IllegalArgumentException if the path is not a JAR or is unreadable
   */
  public static PackageGraph fromJar(java.nio.file.Path jar) {
    return new PackageGraphBuilder().fromJar(jar);
  }

  /**
   * Returns a builder to customize graph construction (for example, to include JDK packages).
   *
   * @return a new {@link PackageGraphBuilder}
   */
  public static PackageGraphBuilder builder() {
    return new PackageGraphBuilder();
  }

  /**
   * Returns the set of all package names in the graph.
   *
   * @return an unmodifiable, sorted set of package names
   */
  public Set<String> getNodes() {
    return nodes;
  }

  /**
   * Returns the set of package names that the given package directly depends on.
   *
   * @param packageName the source package name
   * @return an unmodifiable, sorted set of dependency names; empty if none or unknown package
   */
  public Set<String> getDependencies(String packageName) {
    Objects.requireNonNull(packageName, "packageName");
    return edges.getOrDefault(packageName, Set.of());
  }

  /**
   * Returns the set of package names that directly depend on the given package.
   *
   * @param packageName the target package name
   * @return an unmodifiable, sorted set of dependent names; empty if none or unknown package
   */
  public Set<String> getDependents(String packageName) {
    Objects.requireNonNull(packageName, "packageName");
    Set<String> dependents = new TreeSet<>();
    for (Map.Entry<String, Set<String>> entry : edges.entrySet()) {
      if (entry.getValue().contains(packageName)) {
        dependents.add(entry.getKey());
      }
    }
    return Collections.unmodifiableSet(dependents);
  }

  /**
   * Finds all elementary cycles in the dependency graph.
   *
   * <p>Each cycle is returned as a list of package names, starting with the lexicographically
   * smallest name and repeating it at the end. Cycles are sorted lexicographically by their
   * sequence.
   *
   * @return an unmodifiable list of cycles, each as a list of package names
   */
  public List<List<String>> cycles() {
    return CycleFinder.findCycles(edges);
  }

  /**
   * Computes coupling metrics for the given package.
   *
   * @param packageName the package name
   * @return a {@link PackageMetrics} instance; if the package is unknown, all metrics are zero
   */
  public PackageMetrics metrics(String packageName) {
    Objects.requireNonNull(packageName, "packageName");
    int afferent = getDependents(packageName).size();
    int efferent = getDependencies(packageName).size();
    double instability =
        (afferent + efferent) == 0 ? 0.0 : (double) efferent / (afferent + efferent);
    return new PackageMetrics(packageName, afferent, efferent, instability);
  }

  /**
   * Returns the graph in Graphviz DOT format. Nodes and edges are sorted alphabetically.
   *
   * @return a DOT representation
   */
  public String toDot() {
    StringBuilder sb = new StringBuilder("digraph G {\n");
    for (String node : nodes) {
      sb.append("  \"").append(escapeDot(node)).append("\";\n");
    }
    for (String from : new TreeSet<>(edges.keySet())) {
      for (String to : new TreeSet<>(edges.get(from))) {
        sb.append("  \"")
            .append(escapeDot(from))
            .append("\" -> \"")
            .append(escapeDot(to))
            .append("\";\n");
      }
    }
    sb.append("}");
    return sb.toString();
  }

  /**
   * Returns the graph in Mermaid flowchart format. Nodes and edges are sorted alphabetically.
   *
   * @return a Mermaid representation (without surrounding code fence)
   */
  public String toMermaid() {
    StringBuilder sb = new StringBuilder("graph TD\n");
    for (String node : nodes) {
      sb.append("  ").append(mermaidId(node)).append("[").append(escapeMermaid(node)).append("]\n");
    }
    for (String from : new TreeSet<>(edges.keySet())) {
      for (String to : new TreeSet<>(edges.get(from))) {
        sb.append("  ").append(mermaidId(from)).append(" --> ").append(mermaidId(to)).append("\n");
      }
    }
    return sb.toString().stripTrailing();
  }

  private static String escapeDot(String s) {
    return s.replace("\\", "\\\\").replace("\"", "\\\"");
  }

  private static String mermaidId(String s) {
    StringBuilder sb = new StringBuilder("p_");
    for (int i = 0; i < s.length(); ) {
      int codePoint = s.codePointAt(i);
      i += Character.charCount(codePoint);
      if (codePoint < 128 && Character.isLetterOrDigit(codePoint)) {
        sb.append((char) codePoint);
      } else {
        sb.append('_').append(Integer.toHexString(codePoint)).append('_');
      }
    }
    return sb.toString();
  }

  private static String escapeMermaid(String s) {
    return s.replace("\"", "\\\"");
  }

  /**
   * Returns a simple JSON representation of the graph including nodes, edges, cycles and metrics.
   *
   * @return a JSON string
   */
  public String toJson() {
    StringBuilder sb = new StringBuilder();
    sb.append("{\n");
    sb.append("  \"nodes\": [");
    sb.append(
        nodes.stream().map(n -> "\"" + jsonEscape(n) + "\"").collect(Collectors.joining(", ")));
    sb.append("],\n");
    sb.append("  \"edges\": [");
    List<String> edgeStrs = new ArrayList<>();
    for (String from : new TreeSet<>(edges.keySet())) {
      for (String to : new TreeSet<>(edges.get(from))) {
        edgeStrs.add(
            "{\"from\": \"" + jsonEscape(from) + "\", \"to\": \"" + jsonEscape(to) + "\"}");
      }
    }
    sb.append(String.join(", ", edgeStrs));
    sb.append("],\n");
    sb.append("  \"cycles\": [");
    List<List<String>> cycles = cycles();
    List<String> cycleStrs = new ArrayList<>();
    for (List<String> cycle : cycles) {
      String cycleStr =
          cycle.stream().map(n -> "\"" + jsonEscape(n) + "\"").collect(Collectors.joining(", "));
      cycleStrs.add("[" + cycleStr + "]");
    }
    sb.append(String.join(", ", cycleStrs));
    sb.append("],\n");
    sb.append("  \"metrics\": {\n");
    List<String> metricsStrs = new ArrayList<>();
    for (String node : new TreeSet<>(nodes)) {
      PackageMetrics m = metrics(node);
      metricsStrs.add(
          "    \""
              + jsonEscape(node)
              + "\": {\"Ca\": "
              + m.afferentCoupling()
              + ", \"Ce\": "
              + m.efferentCoupling()
              + ", \"I\": "
              + m.instability()
              + "}");
    }
    sb.append(String.join(",\n", metricsStrs));
    sb.append("\n  }\n");
    sb.append("}");
    return sb.toString();
  }

  private static String jsonEscape(String s) {
    return s.replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t");
  }
}
