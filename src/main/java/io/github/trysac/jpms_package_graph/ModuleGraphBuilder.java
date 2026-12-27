package io.github.trysac.jpms_package_graph;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ModuleVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Builder for {@link ModuleGraph}. Reads {@code module-info.class} files from a directory tree or a
 * JAR.
 */
public final class ModuleGraphBuilder {

  private final Map<String, ModuleInfo> modules = new HashMap<>();

  /** Creates a new builder for module graphs. */
  public ModuleGraphBuilder() {}

  /**
   * Reads all {@code module-info.class} files under the given directory and builds the graph.
   *
   * @param directory the root directory; must exist and be a directory
   * @return a new {@link ModuleGraph}
   * @throws IllegalArgumentException if the directory is invalid or unreadable
   */
  public ModuleGraph fromDirectory(Path directory) {
    if (!Files.isDirectory(directory)) {
      throw new IllegalArgumentException("Not a directory: " + directory);
    }
    try (var stream = Files.walk(directory)) {
      stream
          .filter(Files::isRegularFile)
          .filter(p -> p.getFileName().toString().equals("module-info.class"))
          .forEach(this::processModuleInfo);
    } catch (IOException e) {
      throw new IllegalArgumentException("Failed to read directory: " + directory, e);
    }
    return build();
  }

  /**
   * Reads all {@code module-info.class} files from the given JAR and builds the graph.
   *
   * @param jar the path to the JAR; must exist and be a readable JAR
   * @return a new {@link ModuleGraph}
   * @throws IllegalArgumentException if the JAR is invalid or unreadable
   */
  public ModuleGraph fromJar(Path jar) {
    if (!Files.isRegularFile(jar)) {
      throw new IllegalArgumentException("Not a file: " + jar);
    }
    try (ZipFile zip = new ZipFile(jar.toFile())) {
      var entries = zip.entries();
      while (entries.hasMoreElements()) {
        ZipEntry entry = entries.nextElement();
        if (entry.getName().endsWith("/module-info.class")
            || entry.getName().equals("module-info.class")) {
          try (InputStream in = zip.getInputStream(entry)) {
            processModuleInfoBytes(entry.getName(), in.readAllBytes());
          }
        }
      }
    } catch (IOException e) {
      throw new IllegalArgumentException("Failed to read JAR: " + jar, e);
    }
    return build();
  }

  private void processModuleInfo(Path path) {
    try {
      processModuleInfoBytes(path.toString(), Files.readAllBytes(path));
    } catch (IOException e) {
      throw new IllegalArgumentException("Failed to read module-info.class: " + path, e);
    }
  }

  private void processModuleInfoBytes(String fileName, byte[] bytes) {
    try {
      ClassReader reader = new ClassReader(bytes);
      ModuleInfoCollector collector = new ModuleInfoCollector();
      reader.accept(
          collector, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
      ModuleInfo info = collector.getModuleInfo();
      if (info != null) {
        modules.put(info.name(), info);
      }
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("Failed to parse module-info.class: " + fileName, e);
    }
  }

  private ModuleGraph build() {
    return new ModuleGraph(modules);
  }

  private static final class ModuleInfoCollector extends ClassVisitor {
    private String moduleName;
    private final java.util.List<Require> requires = new java.util.ArrayList<>();
    private final java.util.List<Export> exports = new java.util.ArrayList<>();
    private final java.util.List<Open> opens = new java.util.ArrayList<>();

    ModuleInfoCollector() {
      super(Opcodes.ASM9);
    }

    @Override
    public ModuleVisitor visitModule(String name, int access, String version) {
      this.moduleName = name;
      return new ModuleVisitor(Opcodes.ASM9) {
        @Override
        public void visitRequire(String module, int access, String version) {
          requires.add(new Require(module, access));
        }

        @Override
        public void visitExport(String packaze, int access, String... modules) {
          exports.add(new Export(packaze, access, modules));
        }

        @Override
        public void visitOpen(String packaze, int access, String... modules) {
          opens.add(new Open(packaze, access, modules));
        }
      };
    }

    ModuleInfo getModuleInfo() {
      if (moduleName == null) {
        return null;
      }
      return new ModuleInfo(moduleName, requires, exports, opens);
    }
  }
}
