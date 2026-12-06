package knapsack;

import java.util.Arrays;
import java.util.Comparator;

/** Greedy strategies for the fractional knapsack. */
public final class Greedy {
    private Greedy() {}

    public enum Strategy {
        MAX_VALUE("Highest value first"),
        MIN_WEIGHT("Lowest weight first"),
        MAX_RATIO("Highest value/weight first");

        public final String label;
        Strategy(String label) { this.label = label; }
    }

    public static final class FractionalSolution {
        public final double value;
        /** Selected item identifiers (1-based) in the order they were taken. */
        public final int[] items;
        /** Fraction taken of each selected item (1.0 = whole item). */
        public final double[] fractions;
        public final double weightUsed;

        FractionalSolution(double value, int[] items, double[] fractions, double weightUsed) {
            this.value = value;
            this.items = items;
            this.fractions = fractions;
            this.weightUsed = weightUsed;
        }
    }

    public static FractionalSolution solve(Instance in, Strategy s) {
        int n = in.n;
        int[] w = in.weight, p = in.profit;
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;

        Comparator<Integer> cmp;
        switch (s) {
            case MAX_VALUE:  cmp = (a, b) -> Integer.compare(p[b], p[a]); break;
            case MIN_WEIGHT: cmp = (a, b) -> Integer.compare(w[a], w[b]); break;
            default:         // p_b/w_b vs p_a/w_a compared exactly by cross-multiplication
                cmp = (a, b) -> Long.compare((long) p[b] * w[a], (long) p[a] * w[b]);
        }
        Arrays.sort(order, cmp.thenComparingInt(i -> i)); // ties: smaller identifier first

        int[] items = new int[n];
        double[] fractions = new double[n];
        int k = 0, remaining = in.capacity;
        double value = 0;
        for (int idx = 0; idx < n && remaining > 0; idx++) {
            int i = order[idx];
            if (w[i] <= remaining) {
                remaining -= w[i];
                value += p[i];
                items[k] = i + 1; fractions[k] = 1.0; k++;
            } else {
                double f = (double) remaining / w[i];   // fill the knapsack exactly, then stop
                value += f * p[i];
                items[k] = i + 1; fractions[k] = f; k++;
                remaining = 0;
            }
        }
        return new FractionalSolution(value, Arrays.copyOf(items, k), Arrays.copyOf(fractions, k),
                in.capacity - remaining);
    }
}
