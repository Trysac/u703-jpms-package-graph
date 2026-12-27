package io.github.trysac.jpms_package_graph;

import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

/** A single {@code exports} directive from a module descriptor. */
public final class Export {

  private final String packageName;
  private final Set<String> targets;

  Export(String packageName, int access, String... targets) {
    this.packageName = packageName.replace('/', '.');
    java.util.Collection<String> targetList =
        targets == null ? java.util.List.of() : java.util.Arrays.asList(targets);
    this.targets = Collections.unmodifiableSet(new TreeSet<>(targetList));
  }

  /**
   * The exported package name (in dotted form).
   *
   * @return package name
   */
  public String packageName() {
    return packageName;
  }

  /**
   * The set of modules to which the package is exported; empty if unqualified.
   *
   * @return unmodifiable set of module names
   */
  public Set<String> targets() {
    return targets;
  }

  /**
   * Whether this is a qualified export (has a {@code to} clause).
   *
   * @return true if qualified
   */
  public boolean isQualified() {
    return !targets.isEmpty();
  }
}
