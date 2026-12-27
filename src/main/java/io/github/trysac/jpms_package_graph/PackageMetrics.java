package io.github.trysac.jpms_package_graph;

/**
 * Coupling metrics for a single package: afferent coupling (Ca), efferent coupling (Ce) and
 * instability (I = Ce / (Ca + Ce)).
 */
public final class PackageMetrics {

  private final String packageName;
  private final int afferentCoupling;
  private final int efferentCoupling;
  private final double instability;

  PackageMetrics(
      String packageName, int afferentCoupling, int efferentCoupling, double instability) {
    this.packageName = packageName;
    this.afferentCoupling = afferentCoupling;
    this.efferentCoupling = efferentCoupling;
    this.instability = instability;
  }

  /**
   * The package name.
   *
   * @return package name
   */
  public String packageName() {
    return packageName;
  }

  /**
   * Afferent coupling: the number of packages that depend on this package.
   *
   * @return Ca
   */
  public int afferentCoupling() {
    return afferentCoupling;
  }

  /**
   * Efferent coupling: the number of packages this package depends on.
   *
   * @return Ce
   */
  public int efferentCoupling() {
    return efferentCoupling;
  }

  /**
   * Instability: {@code Ce / (Ca + Ce)}. Returns {@code 0.0} if both couplings are zero.
   *
   * @return I
   */
  public double instability() {
    return instability;
  }
}
