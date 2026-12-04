package knapsack;

/**
 * Exhaustive search over the binary decision tree of the 0/1 knapsack.
 * Level i of the tree decides item i (include / exclude); a leaf is a complete subset.
 * The "include" branch is only generated when the item still fits (feasibility check),
 * so every leaf is a feasible subset and all feasible subsets are enumerated.
 */
public final class ExhaustiveSearch {
    private ExhaustiveSearch() {}

    /** Selections are stored as 64-bit masks in the iterative versions. */
    public static final int MAX_N = 64;
    private static final int CHECK_EVERY = (1 << 14) - 1;

    // ---------------------------------------------------------------- recursive DFS

    public static Solution dfsRecursive(Instance in, Budget budget) {
        RecursiveDfs s = new RecursiveDfs(in, budget);
        s.explore(0, 0, 0, 1);
        // frame state = (i, weight, value) = 12 bytes per active call, plus the two n-byte flag arrays
        long peak = 12L * s.maxDepth + 2L * in.n;
        return new Solution(s.bestValue, Solution.itemsOf(s.best), s.nodes, peak);
    }

    private static final class RecursiveDfs {
        final int n, capacity;
        final int[] w, p;
        final Budget budget;
        final boolean[] current;
        boolean[] best;
        long bestValue = -1, nodes;
        int maxDepth;

        RecursiveDfs(Instance in, Budget budget) {
            n = in.n; capacity = in.capacity; w = in.weight; p = in.profit;
            this.budget = budget;
            current = new boolean[n];
            best = new boolean[n];
        }

        void explore(int i, int weight, long value, int depth) {
            if ((++nodes & CHECK_EVERY) == 0) budget.checkTime();
            if (depth > maxDepth) maxDepth = depth;
            if (i == n) {
                if (value > bestValue) { bestValue = value; best = current.clone(); }
                return;
            }
            if (weight + w[i] <= capacity) {           // include item i
                current[i] = true;
                explore(i + 1, weight + w[i], value + p[i], depth + 1);
                current[i] = false;
            }
            explore(i + 1, weight, value, depth + 1);  // exclude item i
        }
    }

    // ---------------------------------------------------------------- iterative DFS

    public static Solution dfsIterative(Instance in, Budget budget) {
        int n = in.n, capacity = in.capacity;
        if (n > MAX_N) throw new IllegalArgumentException("n > " + MAX_N);
        int[] w = in.weight, p = in.profit;
        // explicit stack of nodes (level, weight, value, mask); at most one pending sibling per level
        int size = n + 2;
        int[] sLevel = new int[size], sWeight = new int[size];
        long[] sValue = new long[size], sMask = new long[size];
        int top = 0, peak = 1;
        long nodes = 0, bestValue = -1, bestMask = 0;
        sLevel[0] = 0; sWeight[0] = 0; sValue[0] = 0; sMask[0] = 0; top = 1;

        while (top > 0) {
            top--;
            int i = sLevel[top], weight = sWeight[top];
            long value = sValue[top], mask = sMask[top];
            if ((++nodes & CHECK_EVERY) == 0) budget.checkTime();
            if (i == n) {
                if (value > bestValue) { bestValue = value; bestMask = mask; }
                continue;
            }
            // push "exclude" first so that "include" is popped first: same order as the recursion
            sLevel[top] = i + 1; sWeight[top] = weight; sValue[top] = value; sMask[top] = mask; top++;
            if (weight + w[i] <= capacity) {
                sLevel[top] = i + 1; sWeight[top] = weight + w[i];
                sValue[top] = value + p[i]; sMask[top] = mask | (1L << i); top++;
            }
            if (top > peak) peak = top;
        }
        return new Solution(bestValue, Solution.itemsOf(bestMask, n), nodes, 24L * peak);
    }

    // ---------------------------------------------------------------- BFS

    /** Level-by-level BFS: the whole frontier of level i is kept to build level i + 1. */
    public static Solution bfs(Instance in, Budget budget) {
        int n = in.n, capacity = in.capacity;
        if (n > MAX_N) throw new IllegalArgumentException("n > " + MAX_N);
        int[] w = in.weight, p = in.profit;
        final long bytesPerNode = 4 + 8 + 8; // weight, value, mask
        int[] curW = {0};
        long[] curV = {0}, curM = {0};
        int curSize = 1;
        long nodes = 1, peakNodes = 1;

        for (int i = 0; i < n; i++) {
            long maxNext = 2L * curSize;
            budget.checkMemory((curSize + maxNext) * bytesPerNode);
            if (maxNext > Integer.MAX_VALUE - 8) throw new Budget.MemoryLimitExceeded(maxNext * bytesPerNode);
            int[] nextW = new int[(int) maxNext];
            long[] nextV = new long[(int) maxNext], nextM = new long[(int) maxNext];
            int nextSize = 0;
            for (int k = 0; k < curSize; k++) {
                int weight = curW[k];
                long value = curV[k], mask = curM[k];
                nextW[nextSize] = weight; nextV[nextSize] = value; nextM[nextSize] = mask; nextSize++;
                if (weight + w[i] <= capacity) {
                    nextW[nextSize] = weight + w[i]; nextV[nextSize] = value + p[i];
                    nextM[nextSize] = mask | (1L << i); nextSize++;
                }
                if ((k & CHECK_EVERY) == 0) budget.checkTime();
            }
            nodes += nextSize;
            peakNodes = Math.max(peakNodes, (long) curSize + nextSize);
            curW = nextW; curV = nextV; curM = nextM; curSize = nextSize;
        }
        long bestValue = -1, bestMask = 0;
        for (int k = 0; k < curSize; k++)
            if (curV[k] > bestValue) { bestValue = curV[k]; bestMask = curM[k]; }
        return new Solution(bestValue, Solution.itemsOf(bestMask, n), nodes, bytesPerNode * peakNodes);
    }
}
