package knapsack;

import java.util.Arrays;

/**
 * Dynamic programming for the 0/1 knapsack.
 *
 * Bottom-up state:  T[i][c] = best value using the first i items with capacity c.
 *   T[0][c] = 0;  T[i][c] = max(T[i-1][c], p_i + T[i-1][c - w_i] if w_i <= c).
 * Top-down state:   F(i, c) = best value using items i..n-1 with capacity c.
 *   F(n, c) = 0;  F(i, c) = max(F(i+1, c), p_i + F(i+1, c - w_i) if w_i <= c).
 * Both keep the full table (int, 4 bytes per cell) so the chosen items can be reconstructed.
 */
public final class DynamicProgramming {
    private DynamicProgramming() {}

    /** Java arrays are indexed by int. */
    private static final long MAX_CELLS = Integer.MAX_VALUE - 8;

    private static int allocate(long cells, Budget budget) {
        budget.checkMemory(cells * 4);
        if (cells > MAX_CELLS) throw new Budget.MemoryLimitExceeded(cells * 4);
        return (int) cells;
    }

    // ---------------------------------------------------------------- bottom-up (tabulation)

    public static Solution bottomUp(Instance in, Budget budget) {
        int n = in.n, cap = in.capacity, cols = cap + 1;
        int[] w = in.weight, p = in.profit;
        int[] t = new int[allocate((long) (n + 1) * cols, budget)]; // row 0 is all zeros

        for (int i = 1; i <= n; i++) {
            budget.checkTime();
            int wi = w[i - 1], pi = p[i - 1];
            int row = i * cols, prev = (i - 1) * cols;
            for (int c = 0; c < cols; c++) {
                int best = t[prev + c];
                if (c >= wi) {
                    int take = t[prev + c - wi] + pi;
                    if (take > best) best = take;
                }
                t[row + c] = best;
            }
        }
        // reconstruction: item i was taken iff it changed the optimum
        boolean[] taken = new boolean[n];
        int c = cap;
        for (int i = n; i >= 1; i--) {
            if (t[i * cols + c] != t[(i - 1) * cols + c]) {
                taken[i - 1] = true;
                c -= w[i - 1];
            }
        }
        long cells = (long) (n + 1) * cols;
        return new Solution(t[n * cols + cap], Solution.itemsOf(taken), cells, 4 * cells);
    }

    // ---------------------------------------------------------------- top-down (memoization)

    public static Solution topDown(Instance in, Budget budget) {
        TopDown s = new TopDown(in, budget);
        long value = s.f(0, in.capacity);
        // reconstruction along the memoized path
        boolean[] taken = new boolean[in.n];
        int c = in.capacity;
        for (int i = 0; i < in.n; i++) {
            if (s.get(i, c) != s.get(i + 1, c)) {
                taken[i] = true;
                c -= in.weight[i];
            }
        }
        // memo table + one recursion frame (i, c) per level
        long bytes = 4L * s.memo.length + 8L * (in.n + 1);
        return new Solution(value, Solution.itemsOf(taken), s.computed, bytes);
    }

    private static final class TopDown {
        final int n, cols;
        final int[] w, p, memo;
        final Budget budget;
        long computed;

        TopDown(Instance in, Budget budget) {
            n = in.n; cols = in.capacity + 1; w = in.weight; p = in.profit;
            this.budget = budget;
            memo = new int[allocate((long) n * cols, budget)];
            Arrays.fill(memo, -1); // -1 = not computed yet (values are >= 0)
        }

        int get(int i, int c) { return i == n ? 0 : memo[i * cols + c]; }

        int f(int i, int c) {
            if (i == n) return 0;
            int k = i * cols + c;
            if (memo[k] >= 0) return memo[k];
            if ((++computed & 0x3FFF) == 0) budget.checkTime();
            int best = f(i + 1, c);
            if (w[i] <= c) {
                int take = p[i] + f(i + 1, c - w[i]);
                if (take > best) best = take;
            }
            memo[k] = best;
            return best;
        }
    }
}
