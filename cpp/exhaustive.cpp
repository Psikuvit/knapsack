// Exhaustive search on the binary decision tree: level i decides item i (include / exclude).
// "Include" is only generated when the item still fits, so every feasible subset is enumerated.
#include "knapsack.hpp"
#include <algorithm>
#include <stdexcept>

namespace {

constexpr std::uint64_t CHECK_EVERY = (1 << 14) - 1;

struct Node {
    std::uint64_t mask; // bit i = item i + 1 selected
    std::int64_t value;
    int weight, level;
};

std::vector<int> itemsOf(std::uint64_t mask) {
    std::vector<int> items;
    for (int i = 0; i < 64; i++) if (mask >> i & 1) items.push_back(i + 1);
    return items;
}

void requireMaskable(const Instance& in) {
    if (in.n > 64) throw std::invalid_argument("n > 64");
}

struct RecursiveDfs {
    const Instance& in;
    const Budget& budget;
    std::vector<char> current, best;
    std::int64_t bestValue = -1;
    std::uint64_t nodes = 0;

    void explore(int i, int weight, std::int64_t value) {
        if ((++nodes & CHECK_EVERY) == 0) budget.checkTime();
        if (i == in.n) {
            if (value > bestValue) { bestValue = value; best = current; }
            return;
        }
        if (weight + in.weight[i] <= in.capacity) { // include item i
            current[i] = 1;
            explore(i + 1, weight + in.weight[i], value + in.profit[i]);
            current[i] = 0;
        }
        explore(i + 1, weight, value);              // exclude item i
    }
};

} // namespace

Solution dfsRecursive(const Instance& in, const Budget& budget) {
    RecursiveDfs s{in, budget, std::vector<char>(in.n), std::vector<char>(in.n)};
    s.explore(0, 0, 0);
    Solution r;
    r.value = s.bestValue;
    for (int i = 0; i < in.n; i++) if (s.best[i]) r.items.push_back(i + 1);
    r.states = s.nodes;
    // the all-"exclude" path always reaches depth n: n + 1 calls holding (i, weight, value) = 16 bytes
    r.peakBytes = 16ull * (in.n + 1) + 2ull * in.n;
    return r;
}

Solution dfsIterative(const Instance& in, const Budget& budget) {
    requireMaskable(in);
    std::vector<Node> stack{{0, 0, 0, 0}};
    stack.reserve(in.n + 2); // at most one pending sibling per level
    std::size_t peak = 1;
    std::uint64_t nodes = 0, bestMask = 0;
    std::int64_t bestValue = -1;
    while (!stack.empty()) {
        Node x = stack.back();
        stack.pop_back();
        if ((++nodes & CHECK_EVERY) == 0) budget.checkTime();
        if (x.level == in.n) {
            if (x.value > bestValue) { bestValue = x.value; bestMask = x.mask; }
            continue;
        }
        int i = x.level;
        // "exclude" is pushed first so that "include" is popped first: same order as the recursion
        stack.push_back({x.mask, x.value, x.weight, i + 1});
        if (x.weight + in.weight[i] <= in.capacity)
            stack.push_back({x.mask | 1ull << i, x.value + in.profit[i], x.weight + in.weight[i], i + 1});
        peak = std::max(peak, stack.size());
    }
    return {bestValue, itemsOf(bestMask), nodes, peak * sizeof(Node)};
}

Solution bfs(const Instance& in, const Budget& budget) {
    requireMaskable(in);
    std::vector<Node> level{{0, 0, 0, 0}};
    std::uint64_t nodes = 1;
    std::size_t peak = 1;
    for (int i = 0; i < in.n; i++) {
        budget.checkMemory(3 * level.size() * sizeof(Node)); // this level + up to twice as many children
        std::vector<Node> next;
        next.reserve(2 * level.size());
        for (std::size_t k = 0; k < level.size(); k++) {
            if ((k & CHECK_EVERY) == 0) budget.checkTime();
            const Node& x = level[k];
            next.push_back({x.mask, x.value, x.weight, i + 1});
            if (x.weight + in.weight[i] <= in.capacity)
                next.push_back({x.mask | 1ull << i, x.value + in.profit[i], x.weight + in.weight[i], i + 1});
        }
        nodes += next.size();
        peak = std::max(peak, level.size() + next.size());
        level = std::move(next);
    }
    auto best = std::max_element(level.begin(), level.end(),
                                 [](const Node& a, const Node& b) { return a.value < b.value; });
    return {best->value, itemsOf(best->mask), nodes, peak * sizeof(Node)};
}
