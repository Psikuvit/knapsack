package knapsack;

/** Time and memory limits for one run. Algorithms call check() regularly and stop by exception. */
public final class Budget {
    public static final class TimeLimitExceeded extends RuntimeException {
        private static final long serialVersionUID = 1L;
        TimeLimitExceeded() { super("time limit", null, false, false); }
    }

    public static final class MemoryLimitExceeded extends RuntimeException {
        private static final long serialVersionUID = 1L;
        MemoryLimitExceeded(long bytes) { super("needs " + bytes + " bytes", null, false, false); }
    }

    public static final Budget UNLIMITED = new Budget(Long.MAX_VALUE, Long.MAX_VALUE);

    private final long deadline;
    public final long memoryLimitBytes;

    private Budget(long deadline, long memoryLimitBytes) {
        this.deadline = deadline;
        this.memoryLimitBytes = memoryLimitBytes;
    }

    public static Budget of(long timeLimitMillis, long memoryLimitBytes) {
        return new Budget(System.nanoTime() + timeLimitMillis * 1_000_000L, memoryLimitBytes);
    }

    public void checkTime() {
        if (deadline != Long.MAX_VALUE && System.nanoTime() > deadline) throw new TimeLimitExceeded();
    }

    public void checkMemory(long bytes) {
        if (bytes > memoryLimitBytes) throw new MemoryLimitExceeded(bytes);
    }
}
