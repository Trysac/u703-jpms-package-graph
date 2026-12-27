package io.github.trysac.jpms_package_graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.ModuleVisitor;
import org.objectweb.asm.Opcodes;

class ModuleGraphTest {

  @TempDir static Path tempDir;
  static Path moduleDir;

  @BeforeAll
  static void createModuleFixtures() throws IOException {
    moduleDir = tempDir.resolve("modules");
    Files.createDirectories(moduleDir);

    // module mod.a: exports p.a, opens p.a.open; requires nothing
    writeModuleInfo(
        moduleDir,
        "mod.a",
        moduleVisitor -> {
          moduleVisitor.visitExport("p/a", 0);
          moduleVisitor.visitOpen("p/a/open", 0);
        });

    // module mod.b: requires mod.a transitive; exports p.b; requires static java.sql
    writeModuleInfo(
        moduleDir,
        "mod.b",
        moduleVisitor -> {
          moduleVisitor.visitRequire("mod.a", Opcodes.ACC_TRANSITIVE, null);
          moduleVisitor.visitRequire("java.sql", Opcodes.ACC_STATIC_PHASE, null);
          moduleVisitor.visitExport("p/b", 0);
        });

    // module mod.c: requires mod.b; exports p.c; opens p.c to mod.b
    writeModuleInfo(
        moduleDir,
        "mod.c",
        moduleVisitor -> {
          moduleVisitor.visitRequire("mod.b", 0, null);
          moduleVisitor.visitExport("p/c", 0);
          moduleVisitor.visitOpen(
              "p/c",
              Opcodes.ACC_TRANSITIVE,
              "mod.b"); // qualified open? not transitive but qualified
        });
  }

  private static void writeModuleInfo(
      Path dir, String moduleName, java.util.function.Consumer<ModuleVisitor> configurator)
      throws IOException {
    ClassWriter cw = new ClassWriter(0);
    cw.visit(Opcodes.V9, Opcodes.ACC_MODULE, "module-info", null, null, null);
    ModuleVisitor mv = cw.visitModule(moduleName, 0, null);
    configurator.accept(mv);
    mv.visitEnd();
    cw.visitEnd();
    byte[] bytes = cw.toByteArray();
    Path file = dir.resolve(moduleName + "-module-info.class");
    Files.write(file, bytes);
    // Need to name it module-info.class in a subdirectory per module? The builder looks for file
    // name "module-info.class".
    // So we should put each module in its own directory with module-info.class.
    // We'll restructure: create subdir per module, write module-info.class there.
    Path subDir = dir.resolve(moduleName);
    Files.createDirectories(subDir);
    Files.write(subDir.resolve("module-info.class"), bytes);
  }

  @Test
  void readsModuleInfoFromDirectory() {
    ModuleGraph graph = ModuleGraph.fromDirectory(moduleDir);
    Set<String> modules = graph.getModuleNames();
    assertEquals(Set.of("mod.a", "mod.b", "mod.c"), modules);

    // mod.a
    List<Require> requiresA = graph.getRequires("mod.a");
    assertTrue(requiresA.isEmpty());
    List<Export> exportsA = graph.getExports("mod.a");
    assertEquals(1, exportsA.size());
    assertEquals("p.a", exportsA.get(0).packageName());
    assertTrue(exportsA.get(0).targets().isEmpty());
    List<Open> opensA = graph.getOpens("mod.a");
    assertEquals(1, opensA.size());
    assertEquals("p.a.open", opensA.get(0).packageName());
    assertTrue(opensA.get(0).targets().isEmpty());

    // mod.b
    List<Require> requiresB = graph.getRequires("mod.b");
    assertEquals(2, requiresB.size());
    Require reqA =
        requiresB.stream().filter(r -> r.moduleName().equals("mod.a")).findFirst().orElseThrow();
    assertTrue(reqA.isTransitive(), "requires transitive is marked as transitive");
    assertFalse(reqA.isStatic());
    Require reqJavaSql =
        requiresB.stream().filter(r -> r.moduleName().equals("java.sql")).findFirst().orElseThrow();
    assertTrue(reqJavaSql.isStatic());
    assertFalse(reqJavaSql.isTransitive());
    List<Export> exportsB = graph.getExports("mod.b");
    assertEquals(1, exportsB.size());
    assertEquals("p.b", exportsB.get(0).packageName());

    // mod.c
    List<Require> requiresC = graph.getRequires("mod.c");
    assertEquals(1, requiresC.size());
    assertEquals("mod.b", requiresC.get(0).moduleName());
    assertFalse(requiresC.get(0).isTransitive());
    List<Export> exportsC = graph.getExports("mod.c");
    assertEquals(1, exportsC.size());
    assertEquals("p.c", exportsC.get(0).packageName());
    List<Open> opensC = graph.getOpens("mod.c");
    assertEquals(1, opensC.size());
    assertEquals("p.c", opensC.get(0).packageName());
    assertEquals(Set.of("mod.b"), opensC.get(0).targets());
  }

  @Test
  @DisplayName("an unused export is listed")
  void unusedExportsListsExportsOfModulesWithNoDependent() {
    ModuleGraph graph = ModuleGraph.fromDirectory(moduleDir);
    List<String> unused = graph.unusedExports();

    // mod.a exports p.a, but mod.b requires mod.a (transitive), so p.a is used.
    // mod.b exports p.b, but mod.c requires mod.b, so p.b is used.
    // mod.c exports p.c, nobody requires mod.c, so p.c should be unused.
    // Also mod.a opens p.a.open (not export), so not considered.
    assertEquals(List.of("p.c"), unused);
  }

  @Test
  void fromJarReadsModuleInfo() throws IOException {
    // Create a jar containing the module-info.class files under their module directories.
    Path jarPath = tempDir.resolve("modules.jar");
    try (java.util.jar.JarOutputStream jarOut =
        new java.util.jar.JarOutputStream(Files.newOutputStream(jarPath))) {
      try (var stream = Files.walk(moduleDir)) {
        stream
            .filter(Files::isRegularFile)
            .filter(p -> p.getFileName().toString().equals("module-info.class"))
            .forEach(
                p -> {
                  try {
                    String entryName = moduleDir.relativize(p).toString().replace('\\', '/');
                    jarOut.putNextEntry(new java.util.jar.JarEntry(entryName));
                    Files.copy(p, jarOut);
                    jarOut.closeEntry();
                  } catch (IOException e) {
                    throw new RuntimeException(e);
                  }
                });
      }
    }

    ModuleGraph jarGraph = ModuleGraph.fromJar(jarPath);
    ModuleGraph dirGraph = ModuleGraph.fromDirectory(moduleDir);
    assertEquals(dirGraph.getModuleNames(), jarGraph.getModuleNames());
    for (String module : dirGraph.getModuleNames()) {
      assertEquals(dirGraph.getRequires(module).size(), jarGraph.getRequires(module).size());
      assertEquals(dirGraph.getExports(module).size(), jarGraph.getExports(module).size());
      assertEquals(dirGraph.getOpens(module).size(), jarGraph.getOpens(module).size());
    }
  }
}
