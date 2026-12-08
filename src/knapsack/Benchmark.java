package knapsack;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Runs every algorithm on the benchmark and writes raw measurements to CSV.
 *
 * Protocol (also described in the report):
 *  - 0/1 algorithms: all 1000 instances for n <= 20, otherwise replicates 1..5 of each family (50 instances).
 *  - Exhaustive search is attempted for n <= 50 only (2^50 nodes is out of reach).
 *  - Each run has a 10 s time limit and a 2 GiB limit on its main data structure.
 *  - A run under 1 s is repeated 5 times and the mean is reported.
 *  - Greedy strategies: all 15 000 instances, 5 repetitions each.
 */
public final class Benchmark {
    public static final long TIME_LIMIT_MS = 10_000;
    public static final long MEMORY_LIMIT = 2L << 30;
    public static final int FULL_SAMPLE_MAX_N = 20;
    public static final int SAMPLE_REPLICATES = 5;
    public static final int EXHAUSTIVE_MAX_N = 50;
    public static final int SOLUTIONS_MAX_N = 1000;
    private static final int REPS = 5;

    private Benchmark() {}

    public static void run(Path dataRoot, Path outDir) throws IOException {
        Files.createDirectories(outDir);
        try (PrintWriter z = csv(outDir.resolve("zero_one.csv"));
             PrintWriter f = csv(outDir.resolve("fractional.csv"));
             PrintWriter fs = csv(outDir.resolve("fractional_solutions.csv"))) {
            z.println("instance_id,family,n,capacity,algorithm,status,value,time_ms,reps,states,peak_bytes,num_selected,selected_items");
            f.println("instance_id,family,n,capacity,strategy,value,time_ms,reps,num_items,num_fractional,weight_used");
            fs.println("instance_id,family,n,strategy,value,selection");
            boolean warmedUp = false;
            for (Path dir : DataLoader.sizeDirs(dataRoot)) {
                List<Instance> all = DataLoader.load(dir);
                int n = DataLoader.sizeOf(dir);
                if (!warmedUp) { warmUp(all); warmedUp = true; }
                List<Instance> sample = sample(all, n);
                log("n=%d: %d instances, 0/1 sample %d", n, all.size(), sample.size());

                for (Instance in : sample) {
                    for (Algorithm a : Algorithm.values()) {
                        if (a.exhaustive && n > EXHAUSTIVE_MAX_N) continue;
                        z.println(measure(a, in));
                    }
                }
                z.flush();
                log("n=%d: 0/1 done", n);

                for (Instance in : all) {
                    boolean keep = n <= SOLUTIONS_MAX_N && sample.contains(in);
                    for (Greedy.Strategy s : Greedy.Strategy.values()) {
                        Greedy.FractionalSolution sol = null;
                        double total = 0;
                        for (int r = 0; r < REPS; r++) {
                            long t0 = System.nanoTime();
                            sol = Greedy.solve(in, s);
                            total += (System.nanoTime() - t0) / 1e6;
                        }
                        int partial = 0;
                        for (double fr : sol.fractions) if (fr < 1.0) partial++;
                        f.println(String.join(",", in.id, in.family, str(in.n), str(in.capacity), s.name(),
                                fmt(sol.value), fmt(total / REPS), str(REPS), str(sol.items.length),
                                str(partial), fmt(sol.weightUsed)));
                        if (keep) fs.println(String.join(",", in.id, in.family, str(in.n), s.name(),
                                fmt(sol.value), selection(sol)));
                    }
                }
                f.flush();
                fs.flush();
                log("n=%d: fractional done", n);
            }
        }
    }

    static List<Instance> sample(List<Instance> all, int n) {
        if (n <= FULL_SAMPLE_MAX_N) return all;
        List<Instance> out = new ArrayList<>();
        for (Instance in : all) if (in.replicate <= SAMPLE_REPLICATES) out.add(in);
        return out;
    }

    /** Lets the JIT compile the hot loops before anything is measured. */
    private static void warmUp(List<Instance> small) {
        for (int round = 0; round < 20; round++)
            for (int k = 0; k < Math.min(200, small.size()); k++) {
                Instance in = small.get(k);
                for (Algorithm a : Algorithm.values()) a.run(in, Budget.UNLIMITED);
                for (Greedy.Strategy s : Greedy.Strategy.values()) Greedy.solve(in, s);
            }
    }

    static String measure(Algorithm a, Instance in) {
        System.gc();
        String status = "OK";
        Solution sol = null;
        long t0 = System.nanoTime();
        try {
            sol = a.run(in, Budget.of(TIME_LIMIT_MS, MEMORY_LIMIT));
        } catch (Budget.TimeLimitExceeded e) {
            status = "TIMEOUT";
        } catch (Budget.MemoryLimitExceeded | OutOfMemoryError e) {
            status = "MEMORY_LIMIT";
        } catch (StackOverflowError e) {
            status = "STACK_OVERFLOW";
        }
        double ms = (System.nanoTime() - t0) / 1e6;
        int reps = 1;
        if (sol != null) {
            String err = sol.check(in);
            if (err != null) throw new IllegalStateException(a + " on " + in.id + ": " + err);
            if (ms < 1000) {
                double total = ms;
                for (int r = 1; r < REPS; r++) {
                    long t = System.nanoTime();
                    a.run(in, Budget.of(TIME_LIMIT_MS, MEMORY_LIMIT));
                    total += (System.nanoTime() - t) / 1e6;
                }
                reps = REPS;
                ms = total / REPS;
            }
        }
        boolean ok = sol != null;
        return String.join(",", in.id, in.family, str(in.n), str(in.capacity), a.name(), status,
                ok ? str(sol.value) : "", ok ? fmt(ms) : "", str(reps),
                ok ? str(sol.states) : "", ok ? str(sol.peakBytes) : "",
                ok ? str(sol.items.length) : "", ok ? join(sol.items) : "");
    }

    static String selection(Greedy.FractionalSolution sol) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < sol.items.length; k++) {
            if (k > 0) sb.append(';');
            sb.append(sol.items[k]).append(':');
            sb.append(sol.fractions[k] == 1.0 ? "1" : String.format(Locale.ROOT, "%.6f", sol.fractions[k]));
        }
        return sb.toString();
    }

    static String join(int[] a) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < a.length; k++) { if (k > 0) sb.append(';'); sb.append(a[k]); }
        return sb.toString();
    }

    static String str(long v) { return Long.toString(v); }

    static String fmt(double v) { return String.format(Locale.ROOT, "%.6f", v); }

    private static PrintWriter csv(Path p) throws IOException {
        return new PrintWriter(new BufferedWriter(Files.newBufferedWriter(p), 1 << 16));
    }

    private static void log(String format, Object... args) {
        System.err.printf(Locale.ROOT, "[%tT] " + format + "%n", prepend(new java.util.Date(), args));
    }

    private static Object[] prepend(Object first, Object[] rest) {
        Object[] out = new Object[rest.length + 1];
        out[0] = first;
        System.arraycopy(rest, 0, out, 1, rest.length);
        return out;
    }
}
