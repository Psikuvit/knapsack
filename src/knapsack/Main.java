package knapsack;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

/**
 * Entry point.
 *   selftest                        brute-force check of every algorithm
 *   bench   [data] [results]        full experiment -> results/*.csv
 *   summary [results] [report]      tables (LaTeX) and figures (PNG) from the CSVs
 *   solve   [data] ID               solve one instance with every algorithm and print the solutions
 */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        // the recursive algorithms need a deep stack (top-down DP recurses n levels)
        Throwable[] failure = new Throwable[1];
        Thread t = new Thread(null, () -> {
            try { dispatch(args); } catch (Throwable e) { failure[0] = e; }
        }, "knapsack", 1L << 28);
        t.start();
        t.join();
        if (failure[0] != null) {
            failure[0].printStackTrace();
            System.exit(1);
        }
    }

    private static void dispatch(String[] args) throws Exception {
        String cmd = args.length > 0 ? args[0] : "";
        switch (cmd) {
            case "selftest": SelfTest.run(); break;
            case "bench":    Benchmark.run(path(args, 1, "data"), path(args, 2, "results")); break;
            case "summary":  Summary.run(path(args, 1, "results"), path(args, 2, "report")); break;
            case "solve":
                if (args.length < 2) { usage(); return; }
                solve(args.length > 2 ? Paths.get(args[1]) : Paths.get("data"), args[args.length - 1]);
                break;
            default: usage();
        }
    }

    private static Path path(String[] args, int i, String def) {
        return Paths.get(args.length > i ? args[i] : def);
    }

    private static void usage() {
        System.out.println("usage: java -cp out knapsack.Main selftest | bench [data] [results] | "
                + "summary [results] [report] | solve [data] INSTANCE_ID");
    }

    private static void solve(Path dataRoot, String id) throws Exception {
        Instance in = null;
        for (Path dir : DataLoader.sizeDirs(dataRoot)) {
            if (!containsId(dir, id)) continue;
            for (Instance x : DataLoader.load(dir)) if (x.id.equals(id)) in = x;
        }
        if (in == null) { System.out.println("Instance " + id + " not found under " + dataRoot); return; }
        System.out.printf(Locale.ROOT, "%s  family=%s  n=%d  W=%d%n%n", in.id, in.family, in.n, in.capacity);

        System.out.println("0/1 knapsack (time limit 60 s each):");
        for (Algorithm a : Algorithm.values()) {
            if (a.exhaustive && in.n > Benchmark.EXHAUSTIVE_MAX_N) {
                System.out.printf("  %-14s skipped (2^%d nodes)%n", a.label, in.n);
                continue;
            }
            long t0 = System.nanoTime();
            try {
                Solution s = a.run(in, Budget.of(60_000, Benchmark.MEMORY_LIMIT));
                double ms = (System.nanoTime() - t0) / 1e6;
                System.out.printf(Locale.ROOT, "  %-14s value=%d  time=%.3f ms  items(%d)=%s%n",
                        a.label, s.value, ms, s.items.length, Benchmark.join(s.items).replace(';', ' '));
            } catch (Budget.TimeLimitExceeded e) {
                System.out.printf("  %-14s TIMEOUT%n", a.label);
            } catch (Budget.MemoryLimitExceeded | OutOfMemoryError e) {
                System.out.printf("  %-14s MEMORY LIMIT (%s)%n", a.label, e.getMessage());
            }
        }
        System.out.println("\nFractional knapsack (item:fraction):");
        for (Greedy.Strategy s : Greedy.Strategy.values()) {
            long t0 = System.nanoTime();
            Greedy.FractionalSolution g = Greedy.solve(in, s);
            double ms = (System.nanoTime() - t0) / 1e6;
            System.out.printf(Locale.ROOT, "  %-27s value=%.4f  time=%.3f ms  %s%n",
                    s.label, g.value, ms, Benchmark.selection(g).replace(';', ' '));
        }
    }

    private static boolean containsId(Path dir, String id) throws Exception {
        try (BufferedReader r = Files.newBufferedReader(Files.list(dir)
                .filter(p -> p.getFileName().toString().startsWith("instances_")).findFirst().get())) {
            for (String line; (line = r.readLine()) != null; ) if (line.startsWith(id + ",")) return true;
        }
        return false;
    }
}
