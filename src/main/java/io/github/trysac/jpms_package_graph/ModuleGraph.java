package io.github.trysac.jpms_package_graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** An immutable graph of JPMS modules, read from {@code module-info.class} files. */
public final class ModuleGraph {

  private final Map<String, ModuleInfo> modules;

  ModuleGraph(Map<String, ModuleInfo> modules) {
    this.modules = Collections.unmodifiableMap(modules);
  }

  /**
   * Creates a module graph from all {@code module-info.class} files under the given directory.
   *
   * @param directory the root directory; must exist and be a directory
   * @return a new {@link ModuleGraph}
   * @throws IllegalArgumentException if the directory is invalid or unreadable
   */
  public static ModuleGraph fromDirectory(java.nio.file.Path directory) {
    return new ModuleGraphBuilder().fromDirectory(directory);
  }

  /**
   * Creates a module graph from all {@code module-info.class} files inside the given JAR.
   *
   * @param jar the path to the JAR; must exist and be a readable JAR
   * @return a new {@link ModuleGraph}
   * @throws IllegalArgumentException if the JAR is invalid or unreadable
   */
  public static ModuleGraph fromJar(java.nio.file.Path jar) {
    return new ModuleGraphBuilder().fromJar(jar);
  }

  /**
   * Returns a builder to customize module graph construction (currently no options).
   *
   * @return a new {@link ModuleGraphBuilder}
   */
  public static ModuleGraphBuilder builder() {
    return new ModuleGraphBuilder();
  }

  /**
   * The set of module names in the graph.
   *
   * @return unmodifiable, sorted set of module names
   */
  public Set<String> getModuleNames() {
    return Collections.unmodifiableSet(new TreeSet<>(modules.keySet()));
  }

  /**
   * The list of requires for the given module, or an empty list if unknown.
   *
   * @param moduleName the module name
   * @return unmodifiable list of {@link Require}
   */
  public List<Require> getRequires(String moduleName) {
    ModuleInfo info = modules.get(moduleName);
    return info == null ? List.of() : info.requires();
  }

  /**
   * The list of exports for the given module, or an empty list if unknown.
   *
   * @param moduleName the module name
   * @return unmodifiable list of {@link Export}
   */
  public List<Export> getExports(String moduleName) {
    ModuleInfo info = modules.get(moduleName);
    return info == null ? List.of() : info.exports();
  }

  /**
   * The list of opens for the given module, or an empty list if unknown.
   *
   * @param moduleName the module name
   * @return unmodifiable list of {@link Open}
   */
  public List<Open> getOpens(String moduleName) {
    ModuleInfo info = modules.get(moduleName);
    return info == null ? List.of() : info.opens();
  }

  /**
   * Finds exported packages that are not used by any other module in the analysed set. A package is
   * considered used if there exists at least one other module that has a {@code requires} directive
   * (non-static?) to the exporting module.
   *
   * @return an unmodifiable, sorted list of package names (dotted form)
   */
  public List<String> unusedExports() {
    Set<String> unused = new TreeSet<>();
    for (ModuleInfo module : modules.values()) {
      for (Export export : module.exports()) {
        boolean used = false;
        for (ModuleInfo other : modules.values()) {
          if (other == module) {
            continue;
          }
          for (Require req : other.requires()) {
            if (req.moduleName().equals(module.name()) && !req.isStatic()) {
              used = true;
              break;
            }
          }
          if (used) {
            break;
          }
        }
        if (!used) {
          unused.add(export.packageName());
        }
      }
    }
    return Collections.unmodifiableList(new ArrayList<>(unused));
  }
}
