package io.github.trysac.jpms_package_graph;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class CycleFinderPropertyTest {

  @Property(tries = 100)
  void cyclesAgreeWithReachabilityModel(@ForAll("randomGraphs") Map<String, Set<String>> graph) {
    List<List<String>> algorithmCycles = CycleFinder.findCycles(graph);
    List<List<String>> naiveCycles = naiveCycleEnumeration(graph);
    assertEquals(
        naiveCycles.size(), algorithmCycles.size(), "cycles agree with the reachability model");
    assertEquals(new HashSet<>(naiveCycles), new HashSet<>(algorithmCycles));
  }

  @Provide
  Arbitrary<Map<String, Set<String>>> randomGraphs() {
    return Arbitraries.integers()
        .between(1, 8)
        .flatMap(
            n -> {
              List<String> nodes = new ArrayList<>();
              for (int i = 0; i < n; i++) {
                nodes.add(String.valueOf((char) ('A' + i)));
              }
              int maxNeighbors = Math.min(3, n);
              Arbitrary<Set<String>> neighborSet =
                  Arbitraries.integers()
                      .between(0, maxNeighbors)
                      .flatMap(
                          size ->
                              Arbitraries.of(nodes)
                                  .list()
                                  .ofSize(size)
                                  .map(list -> new HashSet<>(list)));
              return neighborSet
                  .list()
                  .ofSize(n)
                  .map(
                      sets -> {
                        Map<String, Set<String>> map = new HashMap<>();
                        for (int i = 0; i < n; i++) {
                          map.put(nodes.get(i), sets.get(i));
                        }
                        return map;
                      });
            });
  }

  private List<List<String>> naiveCycleEnumeration(Map<String, Set<String>> adjacency) {
    Set<List<String>> cycles = new HashSet<>();
    for (String start : adjacency.keySet()) {
      List<String> path = new ArrayList<>();
      path.add(start);
      dfs(start, start, adjacency, path, cycles);
    }
    return new ArrayList<>(cycles);
  }

  private void dfs(
      String start,
      String current,
      Map<String, Set<String>> adjacency,
      List<String> path,
      Set<List<String>> cycles) {
    for (String neighbor : adjacency.getOrDefault(current, Set.of())) {
      if (neighbor.equals(start)) {
        List<String> closed = new ArrayList<>(path);
        closed.add(start);
        cycles.add(normalize(closed));
      } else if (!path.contains(neighbor)) {
        path.add(neighbor);
        dfs(start, neighbor, adjacency, path, cycles);
        path.remove(path.size() - 1);
      }
    }
  }

  private static List<String> normalize(List<String> cycle) {
    List<String> open = new ArrayList<>(cycle.subList(0, cycle.size() - 1));
    int minIndex = 0;
    for (int i = 1; i < open.size(); i++) {
      if (open.get(i).compareTo(open.get(minIndex)) < 0) {
        minIndex = i;
      }
    }
    List<String> rotated = new ArrayList<>();
    for (int i = 0; i < open.size(); i++) {
      rotated.add(open.get((minIndex + i) % open.size()));
    }
    rotated.add(rotated.get(0));
    return rotated;
  }
}
