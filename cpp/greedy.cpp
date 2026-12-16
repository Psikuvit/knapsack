// Greedy strategies for the fractional knapsack: sort by a key, take whole items while they fit,
// then the fraction of the next one that fills the knapsack. Only S3 (ratio) is optimal.
#include "knapsack.hpp"
#include <algorithm>
#include <numeric>

FractionalSolution greedy(const Instance& in, Strategy s) {
    const auto& w = in.weight;
    const auto& p = in.profit;
    std::vector<int> order(in.n);
    std::iota(order.begin(), order.end(), 0);

    auto sortBy = [&](auto before) { // ties: smaller identifier first
        std::sort(order.begin(), order.end(),
                  [&](int a, int b) { return before(a, b) || (!before(b, a) && a < b); });
    };
    switch (s) {
        case Strategy::MaxValue:  sortBy([&](int a, int b) { return p[a] > p[b]; }); break;
        case Strategy::MinWeight: sortBy([&](int a, int b) { return w[a] < w[b]; }); break;
        case Strategy::MaxRatio:  // p_a/w_a > p_b/w_b, compared exactly by cross-multiplication
            sortBy([&](int a, int b) { return std::int64_t(p[a]) * w[b] > std::int64_t(p[b]) * w[a]; });
    }

    FractionalSolution r;
    int remaining = in.capacity;
    for (int i : order) {
        if (remaining == 0) break;
        int taken = std::min(w[i], remaining);
        double fraction = double(taken) / w[i];
        remaining -= taken;
        r.value += fraction * p[i];
        r.items.push_back(i + 1);
        r.fractions.push_back(fraction);
    }
    r.weightUsed = in.capacity - remaining;
    return r;
}
