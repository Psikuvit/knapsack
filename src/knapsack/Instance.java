package knapsack;

/** One knapsack instance. Item i (0-based in the arrays) has the identifier i + 1 in the dataset. */
public final class Instance {
    public final String id;
    public final String family;
    public final int n;
    public final int replicate;
    public final int capacity;
    public final int[] weight;
    public final int[] profit;

    public Instance(String id, String family, int n, int replicate, int capacity) {
        this.id = id;
        this.family = family;
        this.n = n;
        this.replicate = replicate;
        this.capacity = capacity;
        this.weight = new int[n];
        this.profit = new int[n];
    }
}
