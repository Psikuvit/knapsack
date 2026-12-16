// Dynamic programming for the 0/1 knapsack. Both versions keep the full table to rebuild the items.
// Top-down:  F(i, c) = best value with items i..n-1 and capacity c;  F(n, c) = 0
//            F(i, c) = max(F(i+1, c), p_i + F(i+1, c - w_i) if w_i <= c)
// Bottom-up: T[i][c] = best value with the first i items and capacity c;  T[0][c] = 0
//            T[i][c] = max(T[i-1][c], p_i + T[i-1][c - w_i] if w_i <= c)
#include "knapsack.hpp"
#include <algorithm>

namespace {

struct TopDown {
    const Instance& in;
    const Budget& budget;
    std::size_t cols;
    std::vector<int> memo; // -1 = not computed yet
    std::uint64_t computed = 0;

    int f(int i, int c) {
        if (i == in.n) return 0;
        int& cell = memo[i * cols + c];
        if (cell >= 0) return cell;
        if ((++computed & 0x3FFF) == 0) budget.checkTime();
        int best = f(i + 1, c);
        if (in.weight[i] <= c) best = std::max(best, in.profit[i] + f(i + 1, c - in.weight[i]));
        return cell = best;
    }
};

} // namespace

Solution dpTopDown(const Instance& in, const Budget& budget) {
    std::size_t cols = std::size_t(in.capacity) + 1, cells = in.n * cols;
    budget.checkMemory(cells * sizeof(int));
    TopDown s{in, budget, cols, std::vector<int>(cells, -1)};
    Solution r;
    r.value = s.f(0, in.capacity);
    int c = in.capacity;
    for (int i = 0; i < in.n; i++) // item i is taken iff skipping it is strictly worse
        if (s.f(i, c) != s.f(i + 1, c)) {
            r.items.push_back(i + 1);
            c -= in.weight[i];
        }
    r.states = s.computed;
    r.peakBytes = cells * sizeof(int) + 8ull * (in.n + 1); // table + (i, c) per recursion level
    return r;
}

Solution dpBottomUp(const Instance& in, const Budget& budget) {
    std::size_t cols = std::size_t(in.capacity) + 1, cells = (in.n + 1) * cols;
    budget.checkMemory(cells * sizeof(int));
    std::vector<int> table(cells); // row 0 = 0
    for (int i = 1; i <= in.n; i++) {
        budget.checkTime();
        const int w = in.weight[i - 1], p = in.profit[i - 1];
        const int* prev = &table[(i - 1) * cols];
        int* row = &table[i * cols];
        for (int c = 0; c <= in.capacity; c++)
            row[c] = c >= w ? std::max(prev[c], prev[c - w] + p) : prev[c];
    }
    Solution r;
    r.value = table[cells - 1];
    int c = in.capacity;
    for (int i = in.n; i >= 1; i--)
        if (table[i * cols + c] != table[(i - 1) * cols + c]) {
            r.items.push_back(i);
            c -= in.weight[i - 1];
        }
    std::reverse(r.items.begin(), r.items.end());
    r.states = cells;
    r.peakBytes = cells * sizeof(int);
    return r;
}
