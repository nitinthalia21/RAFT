package com.raft.framework.utils;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Utility methods for comparing and manipulating collections.
 */
public final class CollectionUtils {

    private CollectionUtils() {}

    // — Order checks ——————————————————————————————————————————————————

    public static <T extends Comparable<T>> boolean isSortedAscending(List<T> list) {
        for (int i = 1; i < list.size(); i++) {
            if (list.get(i - 1).compareTo(list.get(i)) > 0) return false;
        }
        return true;
    }

    public static <T extends Comparable<T>> boolean isSortedDescending(List<T> list) {
        for (int i = 1; i < list.size(); i++) {
            if (list.get(i - 1).compareTo(list.get(i)) < 0) return false;
        }
        return true;
    }

    // — Equality checks ——————————————————————————————————————————————

    public static <T> boolean areEqualIgnoringOrder(Collection<T> a, Collection<T> b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        if (a.size() != b.size()) return false;
        return new HashSet<>(a).equals(new HashSet<>(b));
    }

    public static <T> boolean areEqualInOrder(List<T> a, List<T> b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        return a.equals(b);
    }

    // — Diff / Set operations —————————————————————————————————————————

    public static <T> Set<T> difference(Collection<T> a, Collection<T> b) {
        Set<T> diff = new LinkedHashSet<>(a);
        diff.removeAll(b);
        return diff;
    }
}
