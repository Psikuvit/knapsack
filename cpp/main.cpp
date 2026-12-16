// knapsack selftest | solve DATA INSTANCE_ID | bench DATA RESULTS
#include "knapsack.hpp"
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <exception>
#include <fstream>
#include <iostream>
#include <new>
#include <random>
#include <stdexcept>

namespace fs = std::filesystem;
using Clock = std::chrono::steady_clock;

// Experimental protocol (see README)
constexpr auto TIME_LIMIT = std::chrono::seconds(10);
constexpr std::uint64_t MEMORY_LIMIT = 2ull << 30;
constexpr int FULL_SAMPLE_MAX_N = 20;  // above: replicates 1..5 of each family
constexpr int SAMPLE_REPLICATES = 5;
constexpr int EXHAUSTIVE_MAX_N = 50;
constexpr int SOLUTIONS_MAX_N = 1000;  // fractional solutions are saved up to this size
constexpr int REPS = 5;

struct Algorithm {
    const char *name, *label;
    bool exhaustive;
    Solution (*run)(const Instance&, const Budget&);
};

const Algorithm ALGORITHMS[] = {
    {"DFS_RECURSIVE", "Recursive DFS", true, dfsRecursive},
    {"DFS_ITERATIVE", "Iterative DFS", true, dfsIterative},
    {"BFS", "BFS", true, bfs},
    {"DP_TOP_DOWN", "DP top-down", false, dpTopDown},
    {"DP_BOTTOM_UP", "DP bottom-up", false, dpBottomUp},
};

struct GreedyStrategy {
    const char *name, *label;
    Strategy strategy;
};

const GreedyStrategy STRATEGIES[] = {
    {"MAX_VALUE", "Highest value first", Strategy::MaxValue},
    {"MIN_WEIGHT", "Lowest weight first", Strategy::MinWeight},
    {"MAX_RATIO", "Highest value/weight first", Strategy::MaxRatio},
};

static double msSince(Clock::time_point t0) {
    return std::chrono::duration<double, std::milli>(Clock::now() - t0).count();
}

static void require(bool ok, const std::string& message) {
    if (!ok) throw std::runtime_error(message);
}

/** Throws if the solution is infeasible or its value does not match its items. */
static void check(const Instance& in, const Solution& s, const std::string& who) {
    std::int64_t weight = 0, value = 0;
    int previous = 0;
    for (int id : s.items) {
        require(id > previous && id <= in.n, who + " on " + in.id + ": bad item id");
        previous = id;
        weight += in.weight[id - 1];
        value += in.profit[id - 1];
    }
    require(weight <= in.capacity, who + " on " + in.id + ": overweight");
    require(value == s.value, who + " on " + in.id + ": value does not match the items");
}

static std::string join(const std::vector<int>& items, char separator) {
    std::string out;
    for (int id : items) {
        if (!out.empty()) out += separator;
        out += std::to_string(id);
    }
    return out;
}

/** "item:fraction" pairs in the order taken. */
static std::string join(const FractionalSolution& s, char separator) {
    std::string out;
    for (std::size_t k = 0; k < s.items.size(); k++) {
        if (k) out += separator;
        out += std::to_string(s.items[k]) + ":" + (s.fractions[k] == 1 ? "1" : std::to_string(s.fractions[k]));
    }
    return out;
}

// ------------------------------------------------------------------ selftest

static std::int64_t bruteForce(const Instance& in) {
    std::int64_t best = 0;
    for (int mask = 0; mask < 1 << in.n; mask++) {
        std::int64_t weight = 0, value = 0;
        for (int i = 0; i < in.n; i++)
            if (mask >> i & 1) { weight += in.weight[i]; value += in.profit[i]; }
        if (weight <= in.capacity) best = std::max(best, value);
    }
    return best;
}

static void selfTest() {
    constexpr int TESTS = 3000;
    std::mt19937 rng(42);
    auto random = [&](int lo, int hi) { return std::uniform_int_distribution<int>(lo, hi)(rng); };
    for (int t = 0; t < TESTS; t++) {
        Instance in;
        in.id = "test " + std::to_string(t);
        in.n = random(1, 16);
        int total = 0;
        for (int i = 0; i < in.n; i++) {
            in.weight.push_back(random(1, 30));
            in.profit.push_back(random(0, 30));
            total += in.weight[i];
        }
        in.capacity = random(0, total + 1);

        const std::int64_t optimum = bruteForce(in);
        for (const Algorithm& a : ALGORITHMS) {
            Solution s = a.run(in, Budget{});
            check(in, s, a.name);
            require(s.value == optimum, std::string(a.name) + " is not optimal on " + in.id);
        }

        const double ratio = greedy(in, Strategy::MaxRatio).value;
        require(ratio >= optimum - 1e-9, "fractional optimum below the 0/1 optimum on " + in.id);
        for (const GreedyStrategy& g : STRATEGIES) {
            FractionalSolution s = greedy(in, g.strategy);
            double weight = 0, value = 0;
            for (std::size_t k = 0; k < s.items.size(); k++) {
                require(s.fractions[k] > 0 && s.fractions[k] <= 1, std::string(g.name) + ": bad fraction on " + in.id);
                weight += s.fractions[k] * in.weight[s.items[k] - 1];
                value += s.fractions[k] * in.profit[s.items[k] - 1];
            }
            require(weight <= in.capacity + 1e-6, std::string(g.name) + ": overweight on " + in.id);
            require(std::abs(value - s.value) < 1e-6, std::string(g.name) + ": wrong value on " + in.id);
            require(s.value <= ratio + 1e-9, std::string(g.name) + " beats the ratio strategy on " + in.id);
        }
    }
    std::cout << "Self-test passed: " << TESTS << " random instances checked against brute force.\n";
}

// ------------------------------------------------------------------ solve

static void solve(const fs::path& data, const std::string& id) {
    for (const fs::path& dir : sizeDirs(data))
        for (const Instance& in : load(dir)) {
            if (in.id != id) continue;
            std::printf("%s  family=%s  n=%d  W=%d\n\n0/1 knapsack (time limit 60 s each):\n",
                        in.id.c_str(), in.family.c_str(), in.n, in.capacity);
            for (const Algorithm& a : ALGORITHMS) {
                std::printf("  %-14s ", a.label);
                if (a.exhaustive && in.n > EXHAUSTIVE_MAX_N) {
                    std::printf("skipped (up to 2^%d subsets)\n", in.n);
                    continue;
                }
                auto t0 = Clock::now();
                try {
                    Solution s = a.run(in, Budget{t0 + std::chrono::seconds(60), MEMORY_LIMIT});
                    std::printf("value=%lld  time=%.3f ms  items(%zu)=%s\n", (long long) s.value, msSince(t0),
                                s.items.size(), join(s.items, ' ').c_str());
                } catch (const TimeLimit&) {
                    std::printf("TIMEOUT\n");
                } catch (const MemoryLimit&) {
                    std::printf("MEMORY LIMIT\n");
                } catch (const std::bad_alloc&) {
                    std::printf("MEMORY LIMIT\n");
                }
            }
            std::printf("\nFractional knapsack (item:fraction):\n");
            for (const GreedyStrategy& g : STRATEGIES) {
                auto t0 = Clock::now();
                FractionalSolution s = greedy(in, g.strategy);
                std::printf("  %-27s value=%.4f  time=%.3f ms  %s\n", g.label, s.value, msSince(t0),
                            join(s, ' ').c_str());
            }
            return;
        }
    throw std::runtime_error("Instance " + id + " not found under " + data.string());
}

// ------------------------------------------------------------------ bench

static std::ofstream createCsv(const fs::path& file, const char* header) {
    std::ofstream f(file);
    if (!f) throw std::runtime_error("Cannot write " + file.string());
    f << header << '\n';
    return f;
}

static void measure(std::ostream& out, const Algorithm& a, const Instance& in) {
    out << in.id << ',' << in.family << ',' << in.n << ',' << in.capacity << ',' << a.name << ',';
    auto timedRun = [&](Solution& s) {
        auto t0 = Clock::now();
        s = a.run(in, Budget{t0 + TIME_LIMIT, MEMORY_LIMIT});
        return msSince(t0);
    };
    const char* failure;
    try {
        Solution s;
        double ms = timedRun(s);
        check(in, s, a.name);
        int reps = 1;
        if (ms < 1000) { // short runs: mean of REPS executions
            for (; reps < REPS; reps++) ms += timedRun(s);
            ms /= REPS;
        }
        out << "OK," << s.value << ',' << std::to_string(ms) << ',' << reps << ',' << s.states << ','
            << s.peakBytes << ',' << s.items.size() << ',' << join(s.items, ';') << '\n';
        return;
    } catch (const TimeLimit&) {
        failure = "TIMEOUT";
    } catch (const MemoryLimit&) {
        failure = "MEMORY_LIMIT";
    } catch (const std::bad_alloc&) {
        failure = "MEMORY_LIMIT";
    }
    out << failure << ",,,1,,,,\n";
}

static void bench(const fs::path& data, const fs::path& results) {
    const std::vector<fs::path> dirs = sizeDirs(data); // before the result files are overwritten
    require(!dirs.empty(), "No knapsack_nXXXX folder in " + data.string());
    fs::create_directories(results);
    auto zeroOne = createCsv(results / "zero_one.csv",
        "instance_id,family,n,capacity,algorithm,status,value,time_ms,reps,states,peak_bytes,num_selected,selected_items");
    auto fractional = createCsv(results / "fractional.csv",
        "instance_id,family,n,capacity,strategy,value,time_ms,reps,num_items,num_fractional,weight_used");
    auto solutions = createCsv(results / "fractional_solutions.csv",
        "instance_id,family,n,strategy,value,selection");

    for (const fs::path& dir : dirs) {
        const std::vector<Instance> all = load(dir);
        auto sampled = [](const Instance& in) {
            return in.n <= FULL_SAMPLE_MAX_N || in.replicate <= SAMPLE_REPLICATES;
        };
        for (const Instance& in : all)
            if (sampled(in))
                for (const Algorithm& a : ALGORITHMS)
                    if (!a.exhaustive || in.n <= EXHAUSTIVE_MAX_N) measure(zeroOne, a, in);

        for (const Instance& in : all)
            for (const GreedyStrategy& g : STRATEGIES) {
                FractionalSolution s;
                auto t0 = Clock::now();
                for (int r = 0; r < REPS; r++) s = greedy(in, g.strategy);
                const double ms = msSince(t0) / REPS;
                fractional << in.id << ',' << in.family << ',' << in.n << ',' << in.capacity << ',' << g.name << ','
                           << std::to_string(s.value) << ',' << std::to_string(ms) << ',' << REPS << ','
                           << s.items.size() << ','
                           << std::count_if(s.fractions.begin(), s.fractions.end(), [](double f) { return f < 1; })
                           << ',' << s.weightUsed << '\n';
                if (sampled(in) && in.n <= SOLUTIONS_MAX_N)
                    solutions << in.id << ',' << in.family << ',' << in.n << ',' << g.name << ','
                              << std::to_string(s.value) << ',' << join(s, ';') << '\n';
            }
        zeroOne.flush();
        fractional.flush();
        solutions.flush();
        if (!zeroOne || !fractional || !solutions) throw std::runtime_error("Writing the results failed");
        std::cerr << dir.filename().string() << " done\n";
    }
}

int main(int argc, char** argv) {
    const std::vector<std::string> args(argv + 1, argv + argc);
    try {
        if (args.size() == 1 && args[0] == "selftest") selfTest();
        else if (args.size() == 3 && args[0] == "solve") solve(args[1], args[2]);
        else if (args.size() == 3 && args[0] == "bench") bench(args[1], args[2]);
        else {
            std::cerr << "usage: knapsack selftest | solve DATA INSTANCE_ID | bench DATA RESULTS\n";
            return 2;
        }
    } catch (const std::exception& e) {
        std::cerr << "error: " << e.what() << '\n';
        return 1;
    }
}
