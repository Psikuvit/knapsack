package knapsack;

import java.util.Arrays;

/** Result of a 0/1 knapsack algorithm. */
public final class Solution {
    public final long value;
    /** Selected item identifiers (1-based, ascending). */
    public final int[] items;
    /** Search-tree nodes visited (exhaustive) or DP states computed. */
    public final long states;
    /** Peak size of the algorithm's main data structure, in bytes (see report, Section 5). */
    public final long peakBytes;

    public Solution(long value, int[] items, long states, long peakBytes) {
        this.value = value;
        this.items = items;
        this.states = states;
        this.peakBytes = peakBytes;
    }

    /** Builds the 1-based item list from a "taken" flag array. */
    static int[] itemsOf(boolean[] taken) {
        int[] out = new int[taken.length];
        int k = 0;
        for (int i = 0; i < taken.length; i++) if (taken[i]) out[k++] = i + 1;
        return Arrays.copyOf(out, k);
    }

    /** Builds the 1-based item list from a bit mask (bit i = item i + 1). */
    static int[] itemsOf(long mask, int n) {
        boolean[] taken = new boolean[n];
        for (int i = 0; i < n; i++) taken[i] = (mask >>> i & 1L) != 0;
        return itemsOf(taken);
    }

    /** Null if the solution is feasible and its value matches its items, else an error message. */
    public String check(Instance in) {
        long w = 0, v = 0;
        int prev = 0;
        for (int id : items) {
            if (id <= prev || id > in.n) return "bad item id " + id;
            prev = id;
            w += in.weight[id - 1];
            v += in.profit[id - 1];
        }
        if (w > in.capacity) return "overweight " + w + " > " + in.capacity;
        if (v != value) return "value " + value + " != items profit " + v;
        return null;
    }
}
