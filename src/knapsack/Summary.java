package knapsack;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** Turns results/*.csv into LaTeX tables (report/tables) and PNG figures (report/figures). */
final class Summary {
    private Summary() {}

    private static final Algorithm[] EX = {Algorithm.DFS_RECURSIVE, Algorithm.DFS_ITERATIVE, Algorithm.BFS};
    private static final Algorithm[] DP = {Algorithm.DP_TOP_DOWN, Algorithm.DP_BOTTOM_UP};
    private static final int FAMILY_N_EXHAUSTIVE = 30, FAMILY_N_EXHAUSTIVE_2 = 50, FAMILY_N_DP = 1000;

    static final class Run {
        String id, family, status, items;
        int n;
        long capacity, value, states, peak;
        double ms;
        Algorithm algo;
        boolean ok() { return status.equals("OK"); }
    }

    static final class Frac {
        String id, family;
        int n;
        Greedy.Strategy strategy;
        double value, ms;
    }

    private static final class Inst {
        final String id, family;
        final int n;
        final long capacity;
        final Map<Algorithm, Run> runs = new EnumMap<>(Algorithm.class);
        Inst(Run r) { id = r.id; family = r.family; n = r.n; capacity = r.capacity; }
        boolean allOk(Algorithm... as) {
            for (Algorithm a : as) { Run r = runs.get(a); if (r == null || !r.ok()) return false; }
            return true;
        }
    }

    static void run(Path results, Path report) throws IOException {
        List<Run> runs = readRuns(results.resolve("zero_one.csv"));
        List<Frac> fracs = readFracs(results.resolve("fractional.csv"));
        Path tables = report.resolve("tables"), figs = report.resolve("figures");
        Files.createDirectories(tables);
        Files.createDirectories(figs);

        Map<String, Inst> byId = new LinkedHashMap<>();
        for (Run r : runs) byId.computeIfAbsent(r.id, k -> new Inst(r)).runs.put(r.algo, r);
        TreeMap<Integer, List<Inst>> byN = new TreeMap<>();
        for (Inst in : byId.values()) byN.computeIfAbsent(in.n, k -> new ArrayList<>()).add(in);
        TreeSet<Integer> exN = new TreeSet<>();
        for (Run r : runs) if (r.algo.exhaustive) exN.add(r.n);

        exhaustiveTables(tables, byN, exN);
        statusTable(tables, byN);
        dpTables(tables, byN);
        esVsDp(tables, byN, exN);
        agreement(tables, byN);
        greedyTables(tables, fracs);
        figures(figs, runs, byN, exN, fracs);
        System.out.println("Wrote tables to " + tables + " and figures to " + figs);
    }

    // ------------------------------------------------------------------ exhaustive search

    private static void exhaustiveTables(Path dir, TreeMap<Integer, List<Inst>> byN, TreeSet<Integer> exN)
            throws IOException {
        try (PrintWriter t = tex(dir, "tab_exhaustive_time.tex")) {
            t.println("\\begin{tabular}{rr" + "rr".repeat(EX.length) + "}\\toprule");
            t.print(" & ");
            for (Algorithm a : EX) t.print(" & \\multicolumn{2}{c}{" + a.label + "}");
            t.println("\\\\");
            t.println("$n$ & inst. & solved & mean (ms) & solved & mean (ms) & solved & mean (ms)\\\\\\midrule");
            for (int n : exN) {
                List<Inst> list = byN.get(n);
                t.print(n + " & " + list.size());
                for (Algorithm a : EX) {
                    List<Run> ok = okRuns(list, a);
                    t.print(" & " + ok.size() + " & " + ms(mean(ok, r -> r.ms)));
                }
                t.println("\\\\");
            }
            t.println("\\bottomrule\\end{tabular}");
        }
        try (PrintWriter t = tex(dir, "tab_exhaustive_memory.tex")) {
            t.println("\\begin{tabular}{rrrrrr}\\toprule");
            t.println("$n$ & common inst. & nodes visited & \\multicolumn{3}{c}{peak memory of the search structure}\\\\");
            t.println(" & & (mean) & Recursive DFS & Iterative DFS & BFS\\\\\\midrule");
            for (int n : exN) {
                List<Inst> common = filter(byN.get(n), in -> in.allOk(EX));
                t.print(n + " & " + common.size() + " & "
                        + num(meanInst(common, in -> in.runs.get(Algorithm.DFS_RECURSIVE).states)));
                for (Algorithm a : EX) t.print(" & " + bytes(meanInst(common, in -> in.runs.get(a).peak)));
                t.println("\\\\");
            }
            t.println("\\bottomrule\\end{tabular}");
        }
        try (PrintWriter t = tex(dir, "tab_exhaustive_family.tex")) {
            int a = FAMILY_N_EXHAUSTIVE, b = FAMILY_N_EXHAUSTIVE_2;
            t.println("\\begin{tabular}{lrrrrrrrr}\\toprule");
            t.println(" & \\multicolumn{5}{c}{$n=" + a + "$} & \\multicolumn{3}{c}{$n=" + b + "$}\\\\");
            t.println("family & mean $W$ & nodes (mean) & rec. & iter. & BFS & rec. & iter. & BFS\\\\\\midrule");
            for (String fam : families(byN.get(a))) {
                List<Inst> la = filter(byN.get(a), in -> in.family.equals(fam));
                List<Inst> lb = byN.containsKey(b) ? filter(byN.get(b), in -> in.family.equals(fam)) : List.of();
                t.print(esc(fam) + " & " + num(meanInst(la, in -> in.capacity)) + " & "
                        + num(mean(okRuns(la, Algorithm.DFS_RECURSIVE), r -> r.states)));
                for (Algorithm x : EX) t.print(" & " + okRuns(la, x).size() + "/" + la.size());
                for (Algorithm x : EX) t.print(" & " + okRuns(lb, x).size() + "/" + lb.size());
                t.println("\\\\");
            }
            t.println("\\bottomrule\\end{tabular}");
        }
    }

    private static void statusTable(Path dir, TreeMap<Integer, List<Inst>> byN) throws IOException {
        try (PrintWriter t = tex(dir, "tab_status.tex")) {
            t.println("\\begin{tabular}{rr" + "c".repeat(Algorithm.values().length) + "}\\toprule");
            t.print("$n$ & inst.");
            for (Algorithm a : Algorithm.values()) t.print(" & " + a.label);
            t.println("\\\\\\midrule");
            for (Map.Entry<Integer, List<Inst>> e : byN.entrySet()) {
                t.print(e.getKey() + " & " + e.getValue().size());
                for (Algorithm a : Algorithm.values()) {
                    int ok = 0, to = 0, mem = 0, other = 0, att = 0;
                    for (Inst in : e.getValue()) {
                        Run r = in.runs.get(a);
                        if (r == null) continue;
                        att++;
                        switch (r.status) {
                            case "OK": ok++; break;
                            case "TIMEOUT": to++; break;
                            case "MEMORY_LIMIT": mem++; break;
                            default: other++;
                        }
                    }
                    t.print(" & " + (att == 0 ? "--" : ok + " / " + to + " / " + mem + (other > 0 ? " / " + other : "")));
                }
                t.println("\\\\");
            }
            t.println("\\bottomrule\\end{tabular}");
        }
    }

    // ------------------------------------------------------------------ dynamic programming

    private static void dpTables(Path dir, TreeMap<Integer, List<Inst>> byN) throws IOException {
        try (PrintWriter t = tex(dir, "tab_dp.tex")) {
            t.println("\\begin{tabular}{rrrrrrrrr}\\toprule");
            t.println(" & & \\multicolumn{2}{c}{Top-down} & \\multicolumn{2}{c}{Bottom-up} & TD/BU & TD states & table\\\\");
            t.println("$n$ & mean $W$ & solved & mean (ms) & solved & mean (ms) & time ratio & visited & size\\\\\\midrule");
            for (Map.Entry<Integer, List<Inst>> e : byN.entrySet()) {
                List<Inst> list = e.getValue();
                List<Run> td = okRuns(list, Algorithm.DP_TOP_DOWN), bu = okRuns(list, Algorithm.DP_BOTTOM_UP);
                List<Inst> both = filter(list, in -> in.allOk(DP));
                double ratio = meanInst(both, in -> in.runs.get(Algorithm.DP_TOP_DOWN).ms)
                        / meanInst(both, in -> in.runs.get(Algorithm.DP_BOTTOM_UP).ms);
                double visited = 100 * meanInst(both, in -> (double) in.runs.get(Algorithm.DP_TOP_DOWN).states
                        / ((double) in.n * (in.capacity + 1)));
                t.println(e.getKey() + " & " + num(meanInst(list, in -> in.capacity)) + " & "
                        + td.size() + "/" + list.size() + " & " + ms(mean(td, r -> r.ms)) + " & "
                        + bu.size() + "/" + list.size() + " & " + ms(mean(bu, r -> r.ms)) + " & "
                        + (both.isEmpty() ? "--" : String.format(Locale.ROOT, "%.2f", ratio)) + " & "
                        + (both.isEmpty() ? "--" : String.format(Locale.ROOT, "%.1f\\%%", visited)) + " & "
                        + bytes(mean(bu, r -> r.peak)) + "\\\\");
            }
            t.println("\\bottomrule\\end{tabular}");
        }
        try (PrintWriter t = tex(dir, "tab_dp_family.tex")) {
            int n = FAMILY_N_DP;
            List<Inst> list = byN.get(n);
            t.println("\\begin{tabular}{lrrrrrrr}\\toprule");
            t.println(" & & required & \\multicolumn{2}{c}{Top-down} & \\multicolumn{2}{c}{Bottom-up} & TD states\\\\");
            t.println("family & mean $W$ & table & solved & mean (ms) & solved & mean (ms) & visited\\\\\\midrule");
            for (String fam : families(list)) {
                List<Inst> l = filter(list, in -> in.family.equals(fam));
                List<Run> td = okRuns(l, Algorithm.DP_TOP_DOWN), bu = okRuns(l, Algorithm.DP_BOTTOM_UP);
                double visited = 100 * mean(td, r -> (double) r.states / ((double) r.n * (r.capacity + 1)));
                t.println(esc(fam) + " & " + num(meanInst(l, in -> in.capacity)) + " & "
                        + bytes(meanInst(l, in -> 4.0 * (in.n + 1) * (in.capacity + 1))) + " & "
                        + td.size() + "/" + l.size() + " & " + ms(mean(td, r -> r.ms)) + " & "
                        + bu.size() + "/" + l.size() + " & " + ms(mean(bu, r -> r.ms)) + " & "
                        + (td.isEmpty() ? "--" : String.format(Locale.ROOT, "%.1f\\%%", visited)) + "\\\\");
            }
            t.println("\\bottomrule\\end{tabular}");
        }
    }

    private static void esVsDp(Path dir, TreeMap<Integer, List<Inst>> byN, TreeSet<Integer> exN) throws IOException {
        try (PrintWriter t = tex(dir, "tab_es_vs_dp.tex")) {
            t.println("\\begin{tabular}{rr" + "r".repeat(Algorithm.values().length) + "}\\toprule");
            t.print("$n$ & common inst.");
            for (Algorithm a : Algorithm.values()) t.print(" & " + a.label);
            t.println("\\\\\\midrule");
            for (int n : exN) {
                List<Inst> common = filter(byN.get(n), in -> in.allOk(Algorithm.values()));
                t.print(n + " & " + common.size());
                for (Algorithm a : Algorithm.values()) t.print(" & " + ms(meanInst(common, in -> in.runs.get(a).ms)));
                t.println("\\\\");
            }
            t.println("\\bottomrule\\end{tabular}");
        }
    }

    private static void agreement(Path dir, TreeMap<Integer, List<Inst>> byN) throws IOException {
        try (PrintWriter t = tex(dir, "tab_agreement.tex")) {
            t.println("\\begin{tabular}{rrrrr}\\toprule");
            t.println("$n$ & inst. with $\\geq 2$ solvers & same optimal value & same item set & mean solvers\\\\\\midrule");
            for (Map.Entry<Integer, List<Inst>> e : byN.entrySet()) {
                int cmp = 0, sameValue = 0, sameSet = 0;
                double solvers = 0;
                for (Inst in : e.getValue()) {
                    List<Run> ok = new ArrayList<>();
                    for (Run r : in.runs.values()) if (r.ok()) ok.add(r);
                    if (ok.size() < 2) continue;
                    cmp++;
                    solvers += ok.size();
                    boolean v = true, s = true;
                    for (Run r : ok) {
                        v &= r.value == ok.get(0).value;
                        s &= r.items.equals(ok.get(0).items);
                    }
                    if (v) sameValue++;
                    if (s) sameSet++;
                }
                t.println(e.getKey() + " & " + cmp + " & " + sameValue + " & " + sameSet + " & "
                        + (cmp == 0 ? "--" : String.format(Locale.ROOT, "%.1f", solvers / cmp)) + "\\\\");
            }
            t.println("\\bottomrule\\end{tabular}");
        }
    }

    // ------------------------------------------------------------------ greedy

    private static void greedyTables(Path dir, List<Frac> fracs) throws IOException {
        // instance -> values per strategy
        Map<String, Frac[]> byId = new LinkedHashMap<>();
        for (Frac f : fracs) byId.computeIfAbsent(f.id, k -> new Frac[3])[f.strategy.ordinal()] = f;
        TreeMap<Integer, List<Frac[]>> byN = new TreeMap<>();
        Map<String, List<Frac[]>> byFam = new TreeMap<>();
        for (Frac[] g : byId.values()) {
            byN.computeIfAbsent(g[0].n, k -> new ArrayList<>()).add(g);
            byFam.computeIfAbsent(g[0].family, k -> new ArrayList<>()).add(g);
        }
        Greedy.Strategy[] S = Greedy.Strategy.values();
        try (PrintWriter t = tex(dir, "tab_greedy_time.tex")) {
            t.println("\\begin{tabular}{rr" + "r".repeat(S.length) + "}\\toprule");
            t.println("$n$ & inst. & S1: max value & S2: min weight & S3: max ratio\\\\\\midrule");
            for (Map.Entry<Integer, List<Frac[]>> e : byN.entrySet()) {
                t.print(e.getKey() + " & " + e.getValue().size());
                for (Greedy.Strategy s : S) t.print(" & " + ms(avg(e.getValue(), g -> g[s.ordinal()].ms)));
                t.println("\\\\");
            }
            t.println("\\bottomrule\\end{tabular}");
        }
        try (PrintWriter t = tex(dir, "tab_greedy_quality.tex")) {
            qualityTable(t, "$n$", byN);
        }
        try (PrintWriter t = tex(dir, "tab_greedy_family.tex")) {
            qualityTable(t, "family", byFam);
        }
    }

    private static <K> void qualityTable(PrintWriter t, String head, Map<K, List<Frac[]>> groups) {
        t.println("\\begin{tabular}{lrrrrrrr}\\toprule");
        t.println(" & & \\multicolumn{3}{c}{S1: highest value first} & \\multicolumn{3}{c}{S2: lowest weight first}\\\\");
        t.println(head + " & inst. & mean gap & max gap & optimal & mean gap & max gap & optimal\\\\\\midrule");
        for (Map.Entry<K, List<Frac[]>> e : groups.entrySet()) {
            List<Frac[]> l = e.getValue();
            t.print(esc(String.valueOf(e.getKey())) + " & " + l.size());
            for (int s = 0; s < 2; s++) {
                final int k = s;
                double meanGap = avg(l, g -> gap(g, k));
                double maxGap = 0;
                int opt = 0;
                for (Frac[] g : l) { maxGap = Math.max(maxGap, gap(g, k)); if (gap(g, k) < 1e-9) opt++; }
                t.print(String.format(Locale.ROOT, " & %.2f\\%% & %.2f\\%% & %.1f\\%%", meanGap, maxGap, 100.0 * opt / l.size()));
            }
            t.println("\\\\");
        }
        t.println("\\bottomrule\\end{tabular}");
    }

    /** Relative loss (%) of strategy s against the ratio strategy (the fractional optimum). */
    private static double gap(Frac[] g, int s) {
        double best = g[Greedy.Strategy.MAX_RATIO.ordinal()].value;
        return best <= 0 ? 0 : Math.max(0, 100 * (best - g[s].value) / best);
    }

    // ------------------------------------------------------------------ figures

    private static void figures(Path dir, List<Run> runs, TreeMap<Integer, List<Inst>> byN, TreeSet<Integer> exN,
                                List<Frac> fracs) throws IOException {
        Chart c = new Chart("Exhaustive search: execution time (instances solved by all three)", "number of items n",
                "mean time per instance (ms, log scale)", false, true);
        for (Algorithm a : EX)
            c.line(a.label, series(exN, n -> meanInst(filter(byN.get(n), in -> in.allOk(EX)), in -> in.runs.get(a).ms)));
        c.save(dir.resolve("fig_exhaustive_time.png"));

        c = new Chart("Exhaustive search: time vs nodes visited (every solved run)", "nodes visited (log scale)",
                "time (ms, log scale)", true, true);
        for (Algorithm a : EX) {
            List<double[]> pts = new ArrayList<>();
            for (Run r : runs) if (r.algo == a && r.ok()) pts.add(new double[]{r.states, r.ms});
            c.scatter(a.label, pts);
        }
        c.save(dir.resolve("fig_exhaustive_scatter.png"));

        c = new Chart("Exhaustive search: nodes of the decision tree", "number of items n",
                "nodes (log scale)", false, true);
        c.line("Full tree 2^(n+1) - 1", series(exN, n -> Math.pow(2, n + 1) - 1));
        c.line("Visited by DFS (feasible nodes)", series(exN, n -> mean(okRuns(byN.get(n), Algorithm.DFS_RECURSIVE), r -> r.states)));
        c.save(dir.resolve("fig_exhaustive_nodes.png"));

        c = new Chart("Exhaustive search: peak memory (instances solved by all three)", "number of items n",
                "peak memory of search structure (bytes, log)", false, true);
        for (Algorithm a : EX)
            c.line(a.label, series(exN, n -> meanInst(filter(byN.get(n), in -> in.allOk(EX)), in -> in.runs.get(a).peak)));
        c.save(dir.resolve("fig_exhaustive_memory.png"));

        c = new Chart("Dynamic programming: top-down vs bottom-up", "number of items n (log scale)",
                "mean time (ms, log scale)", true, true);
        for (Algorithm a : DP)
            c.line(a.label, series(byN.keySet(), n -> meanInst(filter(byN.get(n), in -> in.allOk(DP)), in -> in.runs.get(a).ms)));
        c.save(dir.resolve("fig_dp_time.png"));

        c = new Chart("Dynamic programming: time vs table size n(W+1)", "table cells n(W+1) (log scale)",
                "time (ms, log scale)", true, true);
        for (Algorithm a : DP) {
            List<double[]> pts = new ArrayList<>();
            for (Run r : runs) if (r.algo == a && r.ok()) pts.add(new double[]{(double) r.n * (r.capacity + 1), r.ms});
            c.scatter(a.label, pts);
        }
        c.save(dir.resolve("fig_dp_cells.png"));

        c = new Chart("Exhaustive search vs dynamic programming", "number of items n",
                "mean time (ms, log scale)", false, true);
        for (Algorithm a : Algorithm.values())
            c.line(a.label, series(exN, n -> meanInst(filter(byN.get(n), in -> in.allOk(Algorithm.values())), in -> in.runs.get(a).ms)));
        c.save(dir.resolve("fig_es_vs_dp.png"));

        TreeMap<Integer, List<Frac>> fByN = new TreeMap<>();
        for (Frac f : fracs) fByN.computeIfAbsent(f.n, k -> new ArrayList<>()).add(f);
        c = new Chart("Fractional knapsack: greedy strategies, execution time", "number of items n (log scale)",
                "mean time (ms, log scale)", true, true);
        for (Greedy.Strategy s : Greedy.Strategy.values())
            c.line(s.label, series(fByN.keySet(), n -> avg(filter(fByN.get(n), f -> f.strategy == s), f -> f.ms)));
        c.save(dir.resolve("fig_greedy_time.png"));

        Map<String, Frac[]> byId = new LinkedHashMap<>();
        for (Frac f : fracs) byId.computeIfAbsent(f.id, k -> new Frac[3])[f.strategy.ordinal()] = f;
        TreeMap<Integer, List<Frac[]>> gByN = new TreeMap<>();
        for (Frac[] g : byId.values()) gByN.computeIfAbsent(g[0].n, k -> new ArrayList<>()).add(g);
        c = new Chart("Fractional knapsack: loss against the optimum (S3)", "number of items n (log scale)",
                "mean gap to optimal value (%)", true, false).legendAt(0.03, 0.35);
        for (Greedy.Strategy s : Greedy.Strategy.values())
            c.line(s.label, series(gByN.keySet(), n -> avg(gByN.get(n), g -> gap(g, s.ordinal()))));
        c.save(dir.resolve("fig_greedy_gap.png"));
    }

    private interface Fn { double at(int n); }

    private static List<double[]> series(Iterable<Integer> xs, Fn f) {
        List<double[]> out = new ArrayList<>();
        for (int n : xs) { double y = f.at(n); if (!Double.isNaN(y)) out.add(new double[]{n, y}); }
        return out;
    }

    // ------------------------------------------------------------------ helpers

    private static List<Run> okRuns(List<Inst> list, Algorithm a) {
        List<Run> out = new ArrayList<>();
        for (Inst in : list) { Run r = in.runs.get(a); if (r != null && r.ok()) out.add(r); }
        return out;
    }

    private static <T> List<T> filter(List<T> list, Predicate<T> p) {
        List<T> out = new ArrayList<>();
        if (list != null) for (T x : list) if (p.test(x)) out.add(x);
        return out;
    }

    private static List<String> families(List<Inst> list) {
        TreeSet<String> s = new TreeSet<>();
        if (list != null) for (Inst in : list) s.add(in.family);
        return new ArrayList<>(s);
    }

    private static double mean(List<Run> l, ToDoubleFunction<Run> f) { return avg(l, f); }

    private static double meanInst(List<Inst> l, ToDoubleFunction<Inst> f) { return avg(l, f); }

    private static <T> double avg(List<T> l, ToDoubleFunction<T> f) {
        if (l.isEmpty()) return Double.NaN;
        double s = 0;
        for (T x : l) s += f.applyAsDouble(x);
        return s / l.size();
    }

    private static String ms(double v) {
        if (Double.isNaN(v)) return "--";
        if (v < 0.01) return String.format(Locale.ROOT, "%.4f", v);
        if (v < 1) return String.format(Locale.ROOT, "%.3f", v);
        if (v < 100) return String.format(Locale.ROOT, "%.2f", v);
        return String.format(Locale.ROOT, "%,.0f", v).replace(",", "\\,");
    }

    private static String num(double v) {
        if (Double.isNaN(v)) return "--";
        if (v >= 1e7) {
            int e = (int) Math.log10(v);
            return String.format(Locale.ROOT, "$%.2f\\times10^{%d}$", v / Math.pow(10, e), e);
        }
        return String.format(Locale.ROOT, "%,.0f", v).replace(",", "\\,");
    }

    private static String bytes(double v) {
        if (Double.isNaN(v)) return "--";
        String[] u = {"B", "KB", "MB", "GB", "TB"};
        int k = 0;
        while (v >= 1024 && k < u.length - 1) { v /= 1024; k++; }
        return String.format(Locale.ROOT, k == 0 ? "%.0f %s" : "%.1f %s", v, u[k]);
    }

    private static String esc(String s) { return s.replace("_", "\\_"); }

    private static PrintWriter tex(Path dir, String name) throws IOException {
        PrintWriter w = new PrintWriter(Files.newBufferedWriter(dir.resolve(name)));
        w.println("% generated by knapsack.Summary from results/*.csv -- do not edit by hand");
        return w;
    }

    // ------------------------------------------------------------------ CSV reading

    private static List<Run> readRuns(Path file) throws IOException {
        List<Run> out = new ArrayList<>();
        try (BufferedReader r = Files.newBufferedReader(file)) {
            r.readLine();
            for (String line; (line = r.readLine()) != null; ) {
                String[] f = line.split(",", -1);
                Run x = new Run();
                x.id = f[0]; x.family = f[1]; x.n = Integer.parseInt(f[2]); x.capacity = Long.parseLong(f[3]);
                x.algo = Algorithm.valueOf(f[4]); x.status = f[5];
                if (x.ok()) {
                    x.value = Long.parseLong(f[6]); x.ms = Double.parseDouble(f[7]);
                    x.states = Long.parseLong(f[9]); x.peak = Long.parseLong(f[10]);
                }
                x.items = f[12];
                out.add(x);
            }
        }
        return out;
    }

    private static List<Frac> readFracs(Path file) throws IOException {
        List<Frac> out = new ArrayList<>();
        try (BufferedReader r = Files.newBufferedReader(file)) {
            r.readLine();
            for (String line; (line = r.readLine()) != null; ) {
                String[] f = line.split(",", -1);
                Frac x = new Frac();
                x.id = f[0]; x.family = f[1]; x.n = Integer.parseInt(f[2]);
                x.strategy = Greedy.Strategy.valueOf(f[4]);
                x.value = Double.parseDouble(f[5]); x.ms = Double.parseDouble(f[6]);
                out.add(x);
            }
        }
        return out;
    }
}
