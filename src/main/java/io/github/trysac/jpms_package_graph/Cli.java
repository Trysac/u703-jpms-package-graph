package io.github.trysac.jpms_package_graph;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Command-line interface for the jpms-package-graph tool.
 *
 * <p>Usage: {@code jpms-package-graph <jar|dir> [--format text|dot|mermaid|json] [--fail-on-cycles]
 * [--include-jdk]}
 */
public final class Cli {

  private Cli() {}

  /**
   * Runs the CLI with the given arguments, writing output to {@code out} and errors to {@code err}.
   *
   * @param args command-line arguments
   * @param out output stream for normal output
   * @param err output stream for error messages
   * @return exit code: 0 on success, 1 if cycles detected and --fail-on-cycles is set, 2 on error
   */
  public static int run(String[] args, PrintStream out, PrintStream err) {
    if (args.length == 0) {
      printUsage(err);
      return 2;
    }

    Path input = null;
    String format = "text";
    boolean failOnCycles = false;
    boolean includeJdk = false;

    for (int i = 0; i < args.length; i++) {
      String arg = args[i];
      if (arg.startsWith("--format=")) {
        format = arg.substring("--format=".length());
      } else if (arg.equals("--format")) {
        if (i + 1 >= args.length) {
          err.println("Error: --format requires a value");
          printUsage(err);
          return 2;
        }
        format = args[++i];
      } else if (arg.equals("--fail-on-cycles")) {
        failOnCycles = true;
      } else if (arg.equals("--include-jdk")) {
        includeJdk = true;
      } else if (input == null) {
        try {
          input = Path.of(arg);
        } catch (InvalidPathException e) {
          err.println("Error: invalid path: " + e.getMessage());
          return 2;
        }
      } else {
        err.println("Error: unexpected argument: " + arg);
        printUsage(err);
        return 2;
      }
    }

    if (input == null) {
      err.println("Error: missing input path");
      printUsage(err);
      return 2;
    }

    if (!Files.exists(input)) {
      err.println("Error: input path does not exist: " + input);
      return 2;
    }

    PackageGraph graph;
    try {
      if (Files.isDirectory(input)) {
        PackageGraphBuilder builder = PackageGraph.builder();
        if (includeJdk) {
          builder.includeJdk(true);
        }
        graph = builder.fromDirectory(input);
      } else if (input.toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
        PackageGraphBuilder builder = PackageGraph.builder();
        if (includeJdk) {
          builder.includeJdk(true);
        }
        graph = builder.fromJar(input);
      } else {
        err.println("Error: input must be a directory or a .jar file");
        return 2;
      }
    } catch (IllegalArgumentException e) {
      err.println("Error: " + e.getMessage());
      return 2;
    }

    List<List<String>> cycles = graph.cycles();

    try {
      switch (format) {
        case "text":
          printText(graph, cycles, out);
          break;
        case "dot":
          out.println(graph.toDot());
          break;
        case "mermaid":
          out.println(graph.toMermaid());
          break;
        case "json":
          out.println(graph.toJson());
          break;
        default:
          err.println("Error: unknown format: " + format);
          printUsage(err);
          return 2;
      }
    } catch (RuntimeException e) {
      err.println("Error: " + e.getMessage());
      return 2;
    }

    if (failOnCycles && !cycles.isEmpty()) {
      return 1;
    }
    return 0;
  }

  private static void printText(PackageGraph graph, List<List<String>> cycles, PrintStream out) {
    out.println("Nodes:");
    for (String node : graph.getNodes()) {
      out.println(node);
    }
    out.println("\nEdges:");
    for (String from : new java.util.TreeSet<>(graph.getNodes())) {
      for (String to : new java.util.TreeSet<>(graph.getDependencies(from))) {
        out.println(from + " -> " + to);
      }
    }
    out.println("\nCycles:");
    if (cycles.isEmpty()) {
      out.println("(none)");
    } else {
      for (List<String> cycle : cycles) {
        out.println("Cycle: " + String.join(" -> ", cycle));
      }
    }
    out.println("\nMetrics:");
    for (String node : new java.util.TreeSet<>(graph.getNodes())) {
      PackageMetrics m = graph.metrics(node);
      out.println(
          node
              + ": Ca="
              + m.afferentCoupling()
              + ", Ce="
              + m.efferentCoupling()
              + ", I="
              + m.instability());
    }
  }

  private static void printUsage(PrintStream err) {
    err.println("Usage: jpms-package-graph <jar|dir> --format text|dot|mermaid|json");
    err.println("       [--fail-on-cycles] [--include-jdk]");
  }

  /**
   * Entry point; delegates to {@link #run} and exits with its return code.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    System.exit(run(args, System.out, System.err));
  }
}
