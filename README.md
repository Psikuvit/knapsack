# Knapsack Problem: Implementation and Experimental Performance Analysis

USTHB, Advanced Algorithms and Complexity (SOFT.ENG-ING3), 2026/2027.

**Final report (PDF): [Knapsack_Report.pdf](Knapsack_Report.pdf)**

C++17 implementation, standard library only. Every algorithm returns the value **and** the solution
(selected item ids; for the fractional problem, the fraction taken of each item).

| Problem | Algorithms | File |
|---|---|---|
| 0/1 knapsack, exhaustive search | recursive DFS, iterative DFS (explicit stack), level-by-level BFS | `cpp/exhaustive.cpp` |
| 0/1 knapsack, dynamic programming | top-down (memoization), bottom-up (tabulation) | `cpp/dp.cpp` |
| Fractional knapsack, greedy | S1 highest value, S2 lowest weight, S3 highest value/weight first | `cpp/greedy.cpp` |

`cpp/data.cpp` loads the dataset, `cpp/main.cpp` holds the commands below, and `cpp/knapsack.hpp` the shared
types and limits. `results/` contains the raw measurements and `report/` the LaTeX report.

## Dataset

Unzip `knapsack_dataset_students.zip` so that the folders `knapsack_n0010`, ..., `knapsack_n10000` are
directly inside `data/`. It is not committed (about 450 MB).

## Build

From the `cpp` folder, on Windows with MinGW:

```
g++ -std=c++17 -O2 -Wall -Wextra -static "-Wl,--stack,268435456" *.cpp -o knapsack.exe
```

Use PowerShell: g++ can fail silently in Git Bash because of conflicting DLLs. The stack option is for
top-down DP, which recurses up to 10 000 levels. On Linux:

```
g++ -std=c++17 -O2 -Wall -Wextra *.cpp -o knapsack
```

## Run

```
./knapsack selftest                    # 3000 random instances vs brute force
./knapsack solve ../data KB000003      # solve one instance with all 8 algorithms
./knapsack bench ../data ../results    # full experiment, overwrites the CSV files in results/
```

## Experimental protocol

- 0/1 algorithms: all 1000 instances for n = 10 and 20; for n >= 30, replicates 1-5 of each of the
  10 families (50 instances per size). Exhaustive search is attempted up to n = 50.
- Limits per run: 10 s, and 2 GiB for the algorithm's main data structure. Failures are recorded as
  `TIMEOUT` or `MEMORY_LIMIT`; no time is estimated for them.
- Runs under 1 s are repeated 5 times and averaged.
- Greedy strategies: all 15 000 instances, 5 repetitions each.

## Report

`report/main.tex`: compile with pdflatex, e.g. on Overleaf (upload the whole `report/` folder).
