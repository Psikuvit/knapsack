package knapsack;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the benchmark CSV files (instances_nXXXX.csv + items_nXXXX.csv). */
public final class DataLoader {
    private DataLoader() {}

    /** All knapsack_nXXXX folders under the dataset root, sorted by n. */
    public static List<Path> sizeDirs(Path root) throws IOException {
        List<Path> dirs = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(root, "knapsack_n*")) {
            for (Path p : ds) if (Files.isDirectory(p)) dirs.add(p);
        }
        dirs.sort(Comparator.comparingInt(DataLoader::sizeOf));
        return dirs;
    }

    public static int sizeOf(Path dir) {
        return Integer.parseInt(dir.getFileName().toString().substring("knapsack_n".length()));
    }

    public static List<Instance> load(Path dir) throws IOException {
        Path instFile = find(dir, "instances_");
        Path itemFile = find(dir, "items_");
        Map<String, Instance> byId = new LinkedHashMap<>();
        try (BufferedReader r = Files.newBufferedReader(instFile)) {
            r.readLine(); // header: instance_id,family,n,replicate,capacity
            for (String line; (line = r.readLine()) != null; ) {
                if (line.isEmpty()) continue;
                String[] f = line.split(",");
                Instance in = new Instance(f[0], f[1], Integer.parseInt(f[2]),
                        Integer.parseInt(f[3]), Integer.parseInt(f[4]));
                byId.put(in.id, in);
            }
        }
        try (BufferedReader r = Files.newBufferedReader(itemFile)) {
            r.readLine(); // header: instance_id,item_index,weight,profit
            for (String line; (line = r.readLine()) != null; ) {
                if (line.isEmpty()) continue;
                String[] f = line.split(",");
                Instance in = byId.get(f[0]);
                int idx = Integer.parseInt(f[1]);
                if (in == null || idx < 1 || idx > in.n)
                    throw new IOException("Bad item row in " + itemFile + ": " + line);
                in.weight[idx - 1] = Integer.parseInt(f[2]);
                in.profit[idx - 1] = Integer.parseInt(f[3]);
            }
        }
        for (Instance in : byId.values())
            for (int i = 0; i < in.n; i++)
                if (in.weight[i] <= 0 || in.profit[i] < 0)
                    throw new IOException("Missing or invalid item " + (i + 1) + " in " + in.id);
        return new ArrayList<>(byId.values());
    }

    private static Path find(Path dir, String prefix) throws IOException {
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, prefix + "*.csv")) {
            for (Path p : ds) return p;
        }
        throw new IOException("No " + prefix + "*.csv in " + dir);
    }
}
