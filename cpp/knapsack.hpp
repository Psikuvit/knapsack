#pragma once
#include <chrono>
#include <cstddef>
#include <cstdint>
#include <filesystem>
#include <string>
#include <vector>

/** One knapsack instance. Item i (0-based in the vectors) has the identifier i + 1 in the dataset. */
struct Instance {
    std::string id, family;
    int n = 0, replicate = 0, capacity = 0;
    std::vector<int> weight, profit;
};

/** Result of a 0/1 algorithm. */
struct Solution {
    std::int64_t value = 0;
    std::vector<int> items;      // selected identifiers (1-based, ascending)
    std::uint64_t states = 0;    // tree nodes visited, or DP states computed
    std::uint64_t peakBytes = 0; // peak size of the main data structure
};

/** Result of a greedy strategy: items in the order taken, with the fraction of each. */
struct FractionalSolution {
    double value = 0;
    std::vector<int> items;
    std::vector<double> fractions;
    int weightUsed = 0;
};

struct TimeLimit {};
struct MemoryLimit {};

/** Limits of one run; the algorithms call the checks and stop by exception. */
struct Budget {
    std::chrono::steady_clock::time_point deadline = std::chrono::steady_clock::time_point::max();
    std::uint64_t maxBytes = UINT64_MAX;

    void checkTime() const { if (std::chrono::steady_clock::now() > deadline) throw TimeLimit{}; }
    void checkMemory(std::uint64_t bytes) const { if (bytes > maxBytes) throw MemoryLimit{}; }
};

// exhaustive.cpp (the two iterative versions store the selection in 64 bits, so n <= 64)
Solution dfsRecursive(const Instance&, const Budget&);
Solution dfsIterative(const Instance&, const Budget&);
Solution bfs(const Instance&, const Budget&);

// dp.cpp
Solution dpTopDown(const Instance&, const Budget&);
Solution dpBottomUp(const Instance&, const Budget&);

// greedy.cpp
enum class Strategy { MaxValue, MinWeight, MaxRatio };
FractionalSolution greedy(const Instance&, Strategy);

// data.cpp
std::vector<std::filesystem::path> sizeDirs(const std::filesystem::path& root); // sorted by n
std::vector<Instance> load(const std::filesystem::path& dir);
