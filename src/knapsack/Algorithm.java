package knapsack;

/** The five 0/1 knapsack algorithms. */
public enum Algorithm {
    DFS_RECURSIVE("Recursive DFS", true),
    DFS_ITERATIVE("Iterative DFS", true),
    BFS("BFS", true),
    DP_TOP_DOWN("DP top-down", false),
    DP_BOTTOM_UP("DP bottom-up", false);

    public final String label;
    public final boolean exhaustive;

    Algorithm(String label, boolean exhaustive) {
        this.label = label;
        this.exhaustive = exhaustive;
    }

    public Solution run(Instance in, Budget budget) {
        switch (this) {
            case DFS_RECURSIVE: return ExhaustiveSearch.dfsRecursive(in, budget);
            case DFS_ITERATIVE: return ExhaustiveSearch.dfsIterative(in, budget);
            case BFS:           return ExhaustiveSearch.bfs(in, budget);
            case DP_TOP_DOWN:   return DynamicProgramming.topDown(in, budget);
            default:            return DynamicProgramming.bottomUp(in, budget);
        }
    }
}
