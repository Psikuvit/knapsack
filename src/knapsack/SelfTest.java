package knapsack;

import java.util.Random;

/** Checks every algorithm against brute-force enumeration on random small instances. */
public final class SelfTest {
    private SelfTest() {}

    public static void run() {
        Random rnd = new Random(42);
        int tests = 3000;
        for (int t = 0; t < tests; t++) {
            int n = 1 + rnd.nextInt(16);
            int total = 0;
            Instance in = new Instance("T" + t, "random", n, 1, 0);
            for (int i = 0; i < n; i++) {
                in.weight[i] = 1 + rnd.nextInt(30);
                in.profit[i] = rnd.nextInt(31);
                total += in.weight[i];
            }
            Instance inst = withCapacity(in, rnd.nextInt(total + 2));
            long optimum = bruteForce(inst);

            for (Algorithm a : Algorithm.values()) {
                Solution s = a.run(inst, Budget.UNLIMITED);
                String err = s.check(inst);
                require(err == null, a + " invalid on test " + t + ": " + err);
                require(s.value == optimum, a + " value " + s.value + " != optimum " + optimum + " on test " + t);
            }

            double[] v = new double[3];
            for (Greedy.Strategy s : Greedy.Strategy.values()) {
                Greedy.FractionalSolution g = Greedy.solve(inst, s);
                require(g.weightUsed <= inst.capacity + 1e-9, s + " overweight on test " + t);
                double check = 0;
                for (int k = 0; k < g.items.length; k++) {
                    require(g.fractions[k] > 0 && g.fractions[k] <= 1, s + " bad fraction on test " + t);
                    check += g.fractions[k] * inst.profit[g.items[k] - 1];
                }
                require(Math.abs(check - g.value) < 1e-6, s + " value mismatch on test " + t);
                v[s.ordinal()] = g.value;
            }
            double ratio = v[Greedy.Strategy.MAX_RATIO.ordinal()];
            require(ratio >= v[0] - 1e-9 && ratio >= v[1] - 1e-9, "ratio greedy beaten on test " + t);
            require(ratio >= optimum - 1e-9, "fractional optimum below 0/1 optimum on test " + t);
        }
        System.out.println("Self-test passed: " + tests + " random instances, all 5 exact algorithms match "
                + "brute force; greedy-by-ratio is never beaten.");
    }

    private static Instance withCapacity(Instance src, int capacity) {
        Instance in = new Instance(src.id, src.family, src.n, 1, capacity);
        System.arraycopy(src.weight, 0, in.weight, 0, src.n);
        System.arraycopy(src.profit, 0, in.profit, 0, src.n);
        return in;
    }

    private static long bruteForce(Instance in) {
        long best = 0;
        for (int mask = 0; mask < (1 << in.n); mask++) {
            long w = 0, v = 0;
            for (int i = 0; i < in.n; i++)
                if ((mask >> i & 1) != 0) { w += in.weight[i]; v += in.profit[i]; }
            if (w <= in.capacity && v > best) best = v;
        }
        return best;
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
