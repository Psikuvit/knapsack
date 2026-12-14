# Knapsack Problem: Implementation and Experimental Performance Analysis

USTHB, Advanced Algorithms and Complexity (SOFT.ENG-ING3), 2026/2027.

Java implementation of:

| Problem | Algorithms |
|---|---|
| 0/1 knapsack, exhaustive search | recursive DFS, iterative DFS (explicit stack), level-by-level BFS |
| 0/1 knapsack, dynamic programming | top-down with memoization, bottom-up with tabulation |
| Fractional knapsack, greedy | S1 highest value first, S2 lowest weight first, S3 highest value/weight first |

Every algorithm returns the value **and** the solution (selected item ids; for the fractional
problem, the fraction taken of each item).

## Layout

```
src/knapsack/        Java sources (no external dependencies)
  ExhaustiveSearch     recursive DFS, iterative DFS, BFS
  DynamicProgramming   top-down and bottom-up DP
  Greedy               the three fractional strategies
  Benchmark            experiment driver -> results/*.csv
  Summary, Chart       LaTeX tables and PNG figures from the CSVs
  SelfTest             brute-force check of every algorithm
results/             raw measurements (CSV) and the benchmark log
report/              LaTeX report (main.tex), generated tables/ and figures/
data/                benchmark dataset (not committed, see below)
```

## Requirements

JDK 17 or newer. Nothing else.

## Dataset

Unzip `knapsack_dataset_students.zip` so that the folders `knapsack_n0010`, ..., `knapsack_n10000`
are directly inside `data/`. The dataset is not committed (about 450 MB).

## Build and run

```
javac --release 17 -d out src/knapsack/*.java

java -cp out knapsack.Main selftest                   # 3000 random instances vs brute force
java -cp out knapsack.Main solve data KB002001        # demo: solve one instance with all 8 algorithms
java -Xmx6g -cp out knapsack.Main bench data results  # full experiment (about 40 minutes)
java -cp out knapsack.Main summary results report     # regenerate report/tables and report/figures
```

## Experimental protocol

- 0/1 algorithms: all 1000 instances for n = 10 and 20; for n >= 30, replicates 1-5 of each of
  the 10 families (50 instances per size).
- Exhaustive search is attempted up to n = 50.
- Limits per run: 10 s and 2 GiB for the algorithm's main data structure. Failures are recorded as
  `TIMEOUT` or `MEMORY_LIMIT`; no time is estimated for them.
- Runs under 1 s are repeated 5 times and averaged; the JIT is warmed up before measuring.
- Greedy strategies: all 15 000 instances, 5 repetitions each.

## Report

`report/main.tex` (compile with pdflatex, e.g. on Overleaf: upload the whole `report/` folder).
