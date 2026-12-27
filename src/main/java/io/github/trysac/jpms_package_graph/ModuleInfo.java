package io.github.trysac.jpms_package_graph;

import java.util.Collections;
import java.util.List;

/** Data holder for the contents of a {@code module-info.class} file. */
public final class ModuleInfo {

  private final String name;
  private final List<Require> requires;
  private final List<Export> exports;
  private final List<Open> opens;

  ModuleInfo(String name, List<Require> requires, List<Export> exports, List<Open> opens) {
    this.name = name;
    this.requires = Collections.unmodifiableList(requires);
    this.exports = Collections.unmodifiableList(exports);
    this.opens = Collections.unmodifiableList(opens);
  }

  /**
   * The module name.
   *
   * @return module name
   */
  public String name() {
    return name;
  }

  /**
   * The list of {@code requires} directives.
   *
   * @return unmodifiable list of requires
   */
  public List<Require> requires() {
    return requires;
  }

  /**
   * The list of {@code exports} directives.
   *
   * @return unmodifiable list of exports
   */
  public List<Export> exports() {
    return exports;
  }

  /**
   * The list of {@code opens} directives.
   *
   * @return unmodifiable list of opens
   */
  public List<Open> opens() {
    return opens;
  }
}
