package io.github.trysac.jpms_package_graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Finds all elementary cycles in a directed graph using Johnson's algorithm.
 *
 * <p>Each cycle is represented as a list of node names, starting with the lexicographically
 * smallest name and ending with the same name. Cycles are sorted lexicographically by their full
 * sequence.
 */
public final class CycleFinder {

  private CycleFinder() {}

  /**
   * Finds all elementary cycles in the given adjacency map.
   *
   * @param adjacency map from node to its outgoing neighbours; must not be null
   * @return an unmodifiable list of cycles, each as an unmodifiable list of node names
   */
  public static List<List<String>> findCycles(Map<String, Set<String>> adjacency) {
    List<List<String>> rawCycles = new ArrayList<>();
    List<String> nodeList = new ArrayList<>(new TreeSet<>(adjacency.keySet()));

    for (String startNode : nodeList) {
      Set<String> blocked = new HashSet<>();
      Map<String, Set<String>> blockedMap = new HashMap<>();
      List<String> stack = new ArrayList<>();
      circuit(startNode, startNode, adjacency, blocked, blockedMap, stack, rawCycles);
    }

    Set<List<String>> unique = new HashSet<>();
    List<List<String>> normalized = new ArrayList<>();
    for (List<String> cycle : rawCycles) {
      if (cycle.size() < 2) {
        continue;
      }
      List<String> rotated = normalizeCycle(cycle);
      if (unique.add(rotated)) {
        normalized.add(Collections.unmodifiableList(rotated));
      }
    }

    normalized.sort(Comparator.comparing(cycle -> String.join("", cycle)));
    return Collections.unmodifiableList(normalized);
  }

  private static List<String> normalizeCycle(List<String> cycle) {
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

  private static boolean circuit(
      String startNode,
      String currentNode,
      Map<String, Set<String>> adjacency,
      Set<String> blocked,
      Map<String, Set<String>> blockedMap,
      List<String> stack,
      List<List<String>> result) {
    boolean found = false;
    stack.add(currentNode);
    blocked.add(currentNode);

    for (String neighbor : adjacency.getOrDefault(currentNode, Set.of())) {
      if (neighbor.equals(startNode)) {
        List<String> cycle = new ArrayList<>(stack);
        cycle.add(startNode);
        result.add(cycle);
        found = true;
      } else if (!blocked.contains(neighbor)) {
        if (circuit(startNode, neighbor, adjacency, blocked, blockedMap, stack, result)) {
          found = true;
        }
      }
    }

    if (found) {
      unblock(currentNode, blocked, blockedMap);
    } else {
      for (String neighbor : adjacency.getOrDefault(currentNode, Set.of())) {
        blockedMap.computeIfAbsent(neighbor, k -> new HashSet<>()).add(currentNode);
      }
    }

    stack.remove(stack.size() - 1);
    return found;
  }

  private static void unblock(
      String node, Set<String> blocked, Map<String, Set<String>> blockedMap) {
    blocked.remove(node);
    Set<String> list = blockedMap.get(node);
    if (list != null) {
      for (String w : new HashSet<>(list)) {
        if (blocked.contains(w)) {
          unblock(w, blocked, blockedMap);
        }
      }
      blockedMap.remove(node);
    }
  }
}
