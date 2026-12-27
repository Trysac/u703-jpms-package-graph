package io.github.trysac.jpms_package_graph;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Builder for {@link PackageGraph}. Use the static factory methods on {@link PackageGraph} for
 * common cases, or this builder to customize options such as including JDK packages.
 */
public final class PackageGraphBuilder {

  private boolean includeJdk = false;
  private final Set<String> nodes = new TreeSet<>();
  private final Map<String, Set<String>> edges = new TreeMap<>();

  /** Creates a new builder with JDK dependencies excluded by default. */
  public PackageGraphBuilder() {}

  /**
   * Sets whether dependencies on {@code java.*} and {@code jdk.*} packages are included.
   *
   * @param includeJdk {@code true} to include JDK packages in the graph
   * @return this builder
   */
  public PackageGraphBuilder includeJdk(boolean includeJdk) {
    this.includeJdk = includeJdk;
    return this;
  }

  /**
   * Reads all class files under the given directory and builds the graph.
   *
   * @param directory the root directory; must exist and be a directory
   * @return a new {@link PackageGraph}
   * @throws IllegalArgumentException if the directory is invalid or unreadable
   */
  public PackageGraph fromDirectory(Path directory) {
    if (!Files.isDirectory(directory)) {
      throw new IllegalArgumentException("Not a directory: " + directory);
    }
    try (var stream = Files.walk(directory)) {
      stream
          .filter(Files::isRegularFile)
          .filter(p -> p.toString().endsWith(".class"))
          .filter(p -> !p.getFileName().toString().equals("module-info.class"))
          .forEach(this::processClassFile);
    } catch (IOException e) {
      throw new IllegalArgumentException("Failed to read directory: " + directory, e);
    }
    return build();
  }

  /**
   * Reads all class files from the given JAR file and builds the graph.
   *
   * @param jar the path to the JAR; must exist and be a readable JAR
   * @return a new {@link PackageGraph}
   * @throws IllegalArgumentException if the JAR is invalid or unreadable
   */
  public PackageGraph fromJar(Path jar) {
    if (!Files.isRegularFile(jar)) {
      throw new IllegalArgumentException("Not a file: " + jar);
    }
    try (ZipFile zip = new ZipFile(jar.toFile())) {
      var entries = zip.entries();
      while (entries.hasMoreElements()) {
        ZipEntry entry = entries.nextElement();
        if (entry.getName().endsWith(".class")
            && !entry.getName().endsWith("/module-info.class")
            && !entry.getName().equals("module-info.class")) {
          try (InputStream in = zip.getInputStream(entry)) {
            processClassFile(in.readAllBytes());
          }
        }
      }
    } catch (IOException e) {
      throw new IllegalArgumentException("Failed to read JAR: " + jar, e);
    }
    return build();
  }

  private void processClassFile(Path path) {
    try {
      processClassFile(Files.readAllBytes(path));
    } catch (IOException e) {
      throw new IllegalArgumentException("Failed to read class file: " + path, e);
    }
  }

  private void processClassFile(byte[] classBytes) {
    try {
      ClassReader reader = new ClassReader(classBytes);
      String className = reader.getClassName().replace('/', '.'); // e.g. "com.example.Foo"
      String packageName = packageOf(className);
      if (packageName.isEmpty()) {
        return; // ignore classes in the default package
      }
      nodes.add(packageName);

      DependencyCollector collector = new DependencyCollector();
      reader.accept(collector, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

      for (String referenced : collector.getReferencedClassNames()) {
        String referencedPackage = packageOf(referenced);
        if (referencedPackage.isEmpty() || referencedPackage.equals(packageName)) {
          continue;
        }
        if (!includeJdk && isJdkPackage(referencedPackage)) {
          continue;
        }
        edges.computeIfAbsent(packageName, k -> new TreeSet<>()).add(referencedPackage);
      }
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("Failed to parse class file", e);
    }
  }

  private PackageGraph build() {
    return new PackageGraph(nodes, edges);
  }

  private static String packageOf(String className) {
    int lastDot = className.lastIndexOf('.');
    return lastDot < 0 ? "" : className.substring(0, lastDot);
  }

  private static boolean isJdkPackage(String packageName) {
    return packageName.startsWith("java.") || packageName.startsWith("jdk.");
  }

  private static final class DependencyCollector extends ClassVisitor {
    private final Set<String> referencedClassNames = new HashSet<>();

    DependencyCollector() {
      super(Opcodes.ASM9);
    }

    Set<String> getReferencedClassNames() {
      return referencedClassNames;
    }

    @Override
    public void visit(
        int version,
        int access,
        String name,
        String signature,
        String superName,
        String[] interfaces) {
      if (superName != null) {
        addInternalName(superName);
      }
      if (interfaces != null) {
        for (String iface : interfaces) {
          addInternalName(iface);
        }
      }
      if (signature != null) {
        addSignature(signature);
      }
    }

    @Override
    public FieldVisitor visitField(
        int access, String name, String descriptor, String signature, Object value) {
      addTypeDescriptor(descriptor);
      if (signature != null) {
        addSignature(signature);
      }
      return null;
    }

    @Override
    public MethodVisitor visitMethod(
        int access, String name, String descriptor, String signature, String[] exceptions) {
      addMethodDescriptor(descriptor);
      if (signature != null) {
        addSignature(signature);
      }
      if (exceptions != null) {
        for (String exception : exceptions) {
          addInternalName(exception);
        }
      }
      return new MethodDependencyCollector();
    }

    private void addInternalName(String internalName) {
      referencedClassNames.add(Type.getObjectType(internalName).getClassName());
    }

    private void addTypeDescriptor(String descriptor) {
      Type type = Type.getType(descriptor);
      addType(type);
    }

    private void addMethodDescriptor(String descriptor) {
      Type methodType = Type.getMethodType(descriptor);
      for (Type argType : methodType.getArgumentTypes()) {
        addType(argType);
      }
      addType(methodType.getReturnType());
    }

    private void addType(Type type) {
      switch (type.getSort()) {
        case Type.ARRAY:
          addType(type.getElementType());
          break;
        case Type.OBJECT:
          referencedClassNames.add(type.getClassName());
          break;
        default:
          // primitive or method type; ignore
      }
    }

    private void addAnyType(Type type) {
      if (type.getSort() == Type.METHOD) {
        for (Type argument : type.getArgumentTypes()) {
          addType(argument);
        }
        addType(type.getReturnType());
      } else {
        addType(type);
      }
    }

    private void addHandle(Handle handle) {
      if (handle == null) {
        return;
      }
      addInternalName(handle.getOwner());
      String descriptor = handle.getDesc();
      if (descriptor.startsWith("(")) {
        addMethodDescriptor(descriptor);
      } else {
        addTypeDescriptor(descriptor);
      }
    }

    private void addConstant(Object value) {
      if (value instanceof Type type) {
        addAnyType(type);
      } else if (value instanceof Handle handle) {
        addHandle(handle);
      } else if (value instanceof ConstantDynamic constantDynamic) {
        addTypeDescriptor(constantDynamic.getDescriptor());
        addHandle(constantDynamic.getBootstrapMethod());
        int count = constantDynamic.getBootstrapMethodArgumentCount();
        for (int i = 0; i < count; i++) {
          addConstant(constantDynamic.getBootstrapMethodArgument(i));
        }
      }
    }

    private void addSignature(String signature) {
      // Simplistic signature parsing: scan for L<class>; tokens and record them.
      int i = 0;
      while (i < signature.length()) {
        if (signature.charAt(i) == 'L') {
          int start = i + 1;
          int end = start;
          while (end < signature.length() && "<>;:".indexOf(signature.charAt(end)) < 0) {
            end++;
          }
          if (end > start) {
            referencedClassNames.add(signature.substring(start, end).replace('/', '.'));
          }
          i = end;
        } else {
          i++;
        }
      }
    }

    private final class MethodDependencyCollector extends MethodVisitor {
      MethodDependencyCollector() {
        super(Opcodes.ASM9);
      }

      @Override
      public void visitMethodInsn(
          int opcode, String owner, String name, String descriptor, boolean isInterface) {
        addInternalName(owner);
        addMethodDescriptor(descriptor);
      }

      @Override
      public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
        addInternalName(owner);
        addTypeDescriptor(descriptor);
      }

      @Override
      public void visitTypeInsn(int opcode, String type) {
        addInternalName(type);
      }

      @Override
      public void visitLocalVariable(
          String name, String descriptor, String signature, Label start, Label end, int index) {
        addTypeDescriptor(descriptor);
        if (signature != null) {
          addSignature(signature);
        }
      }

      @Override
      public void visitTryCatchBlock(Label start, Label end, Label handler, String type) {
        if (type != null) {
          addInternalName(type);
        }
      }

      @Override
      public void visitInvokeDynamicInsn(
          String name,
          String descriptor,
          Handle bootstrapMethodHandle,
          Object... bootstrapMethodArguments) {
        addMethodDescriptor(descriptor);
        addHandle(bootstrapMethodHandle);
        if (bootstrapMethodArguments != null) {
          for (Object argument : bootstrapMethodArguments) {
            addConstant(argument);
          }
        }
      }

      @Override
      public void visitLdcInsn(Object value) {
        addConstant(value);
      }

      @Override
      public void visitMultiANewArrayInsn(String descriptor, int numDimensions) {
        addTypeDescriptor(descriptor);
      }
    }
  }
}
