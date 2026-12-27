package io.github.trysac.jpms_package_graph;

/** A single {@code requires} directive from a module descriptor. */
public final class Require {

  private final String moduleName;
  private final boolean isTransitive;
  private final boolean isStatic;
  private final boolean isMandated;
  private final boolean isSynthetic;

  Require(String moduleName, int access) {
    this.moduleName = moduleName;
    this.isTransitive = (access & org.objectweb.asm.Opcodes.ACC_TRANSITIVE) != 0;
    this.isStatic = (access & org.objectweb.asm.Opcodes.ACC_STATIC_PHASE) != 0;
    this.isMandated = (access & org.objectweb.asm.Opcodes.ACC_MANDATED) != 0;
    this.isSynthetic = (access & org.objectweb.asm.Opcodes.ACC_SYNTHETIC) != 0;
  }

  /**
   * The module name required.
   *
   * @return module name
   */
  public String moduleName() {
    return moduleName;
  }

  /**
   * Whether the {@code requires transitive} flag is set.
   *
   * @return true if transitive
   */
  public boolean isTransitive() {
    return isTransitive;
  }

  /**
   * Whether the {@code requires static} flag is set.
   *
   * @return true if static
   */
  public boolean isStatic() {
    return isStatic;
  }

  /**
   * Whether the {@code requires mandated} flag is set.
   *
   * @return true if mandated
   */
  public boolean isMandated() {
    return isMandated;
  }

  /**
   * Whether the {@code requires synthetic} flag is set.
   *
   * @return true if synthetic
   */
  public boolean isSynthetic() {
    return isSynthetic;
  }
}
