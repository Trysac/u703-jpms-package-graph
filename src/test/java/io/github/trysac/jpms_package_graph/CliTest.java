package io.github.trysac.jpms_package_graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;

class CliTest {

  @TempDir static Path tempDir;
  static Path compiledDir;
  static Path jarPath;

  private static PrintStream printStream(ByteArrayOutputStream out) {
    return new PrintStream(out, true, StandardCharsets.UTF_8);
  }

  @BeforeAll
  static void setup() throws IOException, URISyntaxException {
    Path sourceDir = Path.of("src/test/resources/fixtures/packages");
    compiledDir = tempDir.resolve("classes");
    FixtureCompiler.compile(sourceDir, compiledDir);

    Path mainClasses =
        Path.of(Cli.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    Path buildDir = mainClasses.getParent();
    jarPath = buildDir.resolve("jpms-package-graph-0.1.0.jar");
    if (!isExecutableJar(jarPath)) {
      buildExecutableJar(mainClasses, jarPath);
    }
  }

  private static boolean isExecutableJar(Path jar) {
    if (!Files.isRegularFile(jar)) {
      return false;
    }
    try (ZipFile zip = new ZipFile(jar.toFile())) {
      var manifestEntry = zip.getEntry("META-INF/MANIFEST.MF");
      if (manifestEntry == null || zip.getEntry("org/objectweb/asm/ClassReader.class") == null) {
        return false;
      }
      Manifest manifest;
      try (var in = zip.getInputStream(manifestEntry)) {
        manifest = new Manifest(in);
      }
      return manifest.getMainAttributes().getValue(Attributes.Name.MAIN_CLASS) != null;
    } catch (IOException e) {
      return false;
    }
  }

  private static void buildExecutableJar(Path mainClasses, Path jarPath)
      throws IOException, URISyntaxException {
    Files.createDirectories(jarPath.getParent());
    Manifest manifest = new Manifest();
    manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
    manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, Cli.class.getName());
    try (JarOutputStream jarOut = new JarOutputStream(Files.newOutputStream(jarPath), manifest)) {
      if (Files.exists(mainClasses)) {
        try (var stream = Files.walk(mainClasses)) {
          stream
              .filter(Files::isRegularFile)
              .filter(p -> p.toString().endsWith(".class"))
              .forEach(
                  p -> {
                    try {
                      String entryName = mainClasses.relativize(p).toString().replace('\\', '/');
                      jarOut.putNextEntry(new JarEntry(entryName));
                      Files.copy(p, jarOut);
                      jarOut.closeEntry();
                    } catch (IOException e) {
                      throw new RuntimeException(e);
                    }
                  });
        }
      }
      Path asmLocation =
          Path.of(ClassReader.class.getProtectionDomain().getCodeSource().getLocation().toURI());
      if (Files.isRegularFile(asmLocation) && asmLocation.toString().endsWith(".jar")) {
        try (ZipFile zip = new ZipFile(asmLocation.toFile())) {
          var entries = zip.entries();
          while (entries.hasMoreElements()) {
            var entry = entries.nextElement();
            if (!entry.isDirectory()
                && !entry.getName().startsWith("META-INF/")
                && !entry.getName().equals("module-info.class")) {
              jarOut.putNextEntry(new JarEntry(entry.getName()));
              try (var in = zip.getInputStream(entry)) {
                in.transferTo(jarOut);
              }
              jarOut.closeEntry();
            }
          }
        }
      }
    }
  }

  @Test
  @DisplayName("jpms-package-graph <jar|dir> --format text|dot|mermaid|json")
  void cliTextFormatExits0AndPrintsGraph() throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    int exit =
        Cli.run(
            new String[] {compiledDir.toString(), "--format", "text"},
            printStream(out),
            printStream(err));
    assertEquals(0, exit);
    String output = out.toString(StandardCharsets.UTF_8);
    assertTrue(output.contains("Nodes:"));
    assertTrue(output.contains("a"));
    assertTrue(output.contains("a -> b"));
    assertTrue(output.contains("Cycle: a -> b -> c -> a"));
    assertTrue(output.contains("Metrics:"));
  }

  @Test
  @DisplayName("a .JAR input in upper case is accepted as a jar")
  void cliAcceptsUpperCaseJarExtension() throws IOException {
    Path upperJar = tempDir.resolve("PACKAGES.JAR");
    Files.copy(jarPath, upperJar, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    int exit =
        Cli.run(
            new String[] {upperJar.toString(), "--format", "text"},
            printStream(out),
            printStream(err));
    assertEquals(0, exit, err.toString(StandardCharsets.UTF_8));
    assertTrue(out.toString(StandardCharsets.UTF_8).contains("Nodes:"));
  }

  @Test
  void cliDotAndMermaidFormatsAreDeterministic() throws IOException {
    ByteArrayOutputStream out1 = new ByteArrayOutputStream();
    Cli.run(
        new String[] {compiledDir.toString(), "--format", "dot"},
        printStream(out1),
        printStream(new ByteArrayOutputStream()));
    ByteArrayOutputStream out2 = new ByteArrayOutputStream();
    Cli.run(
        new String[] {compiledDir.toString(), "--format", "dot"},
        printStream(out2),
        printStream(new ByteArrayOutputStream()));
    assertEquals(out1.toString(StandardCharsets.UTF_8), out2.toString(StandardCharsets.UTF_8));

    ByteArrayOutputStream out3 = new ByteArrayOutputStream();
    Cli.run(
        new String[] {compiledDir.toString(), "--format", "mermaid"},
        printStream(out3),
        printStream(new ByteArrayOutputStream()));
    ByteArrayOutputStream out4 = new ByteArrayOutputStream();
    Cli.run(
        new String[] {compiledDir.toString(), "--format", "mermaid"},
        printStream(out4),
        printStream(new ByteArrayOutputStream()));
    assertEquals(out3.toString(StandardCharsets.UTF_8), out4.toString(StandardCharsets.UTF_8));
  }

  @Test
  void cliJsonFormatProducesValidJson() throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    int exit =
        Cli.run(
            new String[] {compiledDir.toString(), "--format", "json"},
            printStream(out),
            printStream(new ByteArrayOutputStream()));
    assertEquals(0, exit);
    String json = out.toString(StandardCharsets.UTF_8);
    assertTrue(json.startsWith("{"));
    assertTrue(json.contains("\"nodes\""));
    assertTrue(json.contains("\"cycles\""));
  }

  @Test
  void cliFailOnCyclesExits1WhenCyclesPresent() throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    int exit =
        Cli.run(
            new String[] {compiledDir.toString(), "--fail-on-cycles"},
            printStream(out),
            printStream(err));
    assertEquals(1, exit);
  }

  @Test
  void cliMissingInputExits2() throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    int exit = Cli.run(new String[] {}, printStream(out), printStream(err));
    assertEquals(2, exit);
  }

  @Test
  void cliUnreadableInputExits2() throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    int exit = Cli.run(new String[] {"nonexistent"}, printStream(out), printStream(err));
    assertEquals(2, exit);
  }

  @Test
  void cliRunsAsSeparateProcessFromJar() throws IOException, InterruptedException {
    // Run the packed jar on the fixture classes directory.
    ProcessBuilder pb =
        new ProcessBuilder("java", "-jar", jarPath.toString(), compiledDir.toString());
    pb.redirectErrorStream(true);
    Process process = pb.start();
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    int exit = process.waitFor();
    assertEquals(0, exit);
    assertTrue(output.contains("Nodes:"), "java -jar output should contain Nodes:");
  }
}
