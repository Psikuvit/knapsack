// Reads the benchmark CSV files: knapsack_nXXXX/{instances,items}_nXXXX.csv
#include "knapsack.hpp"
#include <algorithm>
#include <fstream>
#include <stdexcept>
#include <unordered_map>

namespace fs = std::filesystem;

static const std::string PREFIX = "knapsack_n";

static std::ifstream openCsv(const fs::path& file) {
    std::ifstream f(file);
    if (!f) throw std::runtime_error("Cannot open " + file.string());
    std::string header;
    std::getline(f, header);
    return f;
}

std::vector<fs::path> sizeDirs(const fs::path& root) {
    std::vector<fs::path> dirs;
    for (const auto& e : fs::directory_iterator(root))
        if (e.is_directory() && e.path().filename().string().rfind(PREFIX, 0) == 0) dirs.push_back(e.path());
    auto size = [](const fs::path& d) { return std::stoi(d.filename().string().substr(PREFIX.size())); };
    std::sort(dirs.begin(), dirs.end(), [&](const fs::path& a, const fs::path& b) { return size(a) < size(b); });
    return dirs;
}

std::vector<Instance> load(const fs::path& dir) {
    const std::string suffix = dir.filename().string().substr(PREFIX.size() - 1) + ".csv"; // "nXXXX.csv"
    std::vector<Instance> all;
    std::unordered_map<std::string, std::size_t> index;
    char comma;

    auto f = openCsv(dir / ("instances_" + suffix)); // instance_id,family,n,replicate,capacity
    for (Instance in; std::getline(f, in.id, ',');) {
        if (!(std::getline(f, in.family, ',') >> in.n >> comma >> in.replicate >> comma >> in.capacity)
            || in.n < 1 || in.capacity < 0)
            throw std::runtime_error("Bad row for " + in.id + " in instances_" + suffix);
        f >> std::ws;
        in.weight.assign(in.n, 0);
        in.profit.assign(in.n, 0);
        index[in.id] = all.size();
        all.push_back(in);
    }

    auto g = openCsv(dir / ("items_" + suffix)); // instance_id,item_index,weight,profit
    int i, w, p;
    for (std::string id; std::getline(g, id, ',');) {
        auto it = index.find(id);
        if (!(g >> i >> comma >> w >> comma >> p) || it == index.end() || i < 1 || i > all[it->second].n
            || w < 1 || p < 0)
            throw std::runtime_error("Bad row for " + id + " in items_" + suffix);
        g >> std::ws;
        all[it->second].weight[i - 1] = w;
        all[it->second].profit[i - 1] = p;
    }
    for (const Instance& in : all)
        if (std::count(in.weight.begin(), in.weight.end(), 0))
            throw std::runtime_error("Missing items in " + in.id);
    return all;
}
