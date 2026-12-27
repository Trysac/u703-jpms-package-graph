package io.github.trysac.jpms_package_graph;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/** Test utility to compile Java source files from test resources into a temporary directory. */
final class FixtureCompiler {

  private FixtureCompiler() {}

  /**
   * Compiles all .java files under the given source directory (recursively) into the target
   * directory.
   *
   * @param sourceDir the directory containing .java files
   * @param targetDir the output directory; will be created if necessary
   * @throws IOException if an I/O error occurs
   */
  static void compile(Path sourceDir, Path targetDir) throws IOException {
    List<Path> sources = new ArrayList<>();
    try (var stream = Files.walk(sourceDir)) {
      stream
          .filter(Files::isRegularFile)
          .filter(p -> p.toString().endsWith(".java"))
          .forEach(sources::add);
    }
    if (sources.isEmpty()) {
      return;
    }
    Files.createDirectories(targetDir);
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    if (compiler == null) {
      throw new IllegalStateException("No system Java compiler available");
    }
    List<String> arguments = new ArrayList<>();
    arguments.add("-d");
    arguments.add(targetDir.toString());
    for (Path src : sources) {
      arguments.add(src.toString());
    }
    int result = compiler.run(null, null, null, arguments.toArray(new String[0]));
    if (result != 0) {
      throw new IllegalStateException("Compilation failed");
    }
  }
}
