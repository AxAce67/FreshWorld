package sh.aki.freshworld.world;

import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.World;
import org.bukkit.WorldCreator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Makes and unloads the worlds, and carries over what the admins set in the one before. */
public final class Worlds {

    private static final String DIFFICULTY = "difficulty";
    private static final String PAPER = "paper-world.yml";

    private Worlds() {
    }

    public static Path folder(String name) {
        return WorldFiles.folder(Bukkit.getWorldContainer().toPath(),
                Bukkit.getWorlds().getFirst().getWorldFolder().toPath(), name);
    }

    public static List<Path> loadedFolders() {
        return Bukkit.getWorlds().stream().map(w -> w.getWorldFolder().toPath()).toList();
    }

    /** Whether a world of the server has that name that this set did not make. */
    public static boolean taken(String name, String key) {
        // Worlds from before 26.1 may still be next to the main one.
        return !WorldFiles.free(folder(name), key)
                || !WorldFiles.free(Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize().resolve(name), key);
    }

    /** Loads the world, or makes it when there is none. */
    public static World open(String name, Dim dim, long seed, String key) throws IOException {
        World loaded = Bukkit.getWorld(name);
        if (loaded != null) {
            return loaded;
        }
        WorldFiles.mark(folder(name), key);
        World w = new WorldCreator(name).environment(dim.environment()).seed(seed).generator(new VanillaTerrain())
                .keepSpawnLoaded(TriState.FALSE).createWorld();
        if (w == null) {
            throw new IOException("the server did not make the world " + name);
        }
        Path folder = w.getWorldFolder().toPath();
        if (!WorldFiles.marked(folder, key)) {
            WorldFiles.mark(folder, key);
        }
        return w;
    }

    /** Game rules and difficulty, to set again in the next world. */
    @SuppressWarnings("deprecation") // the names as text, which stay the same when the rules' classes change
    public static Map<String, String> rules(World w) {
        Map<String, String> rules = new LinkedHashMap<>();
        for (String rule : w.getGameRules()) {
            String v = w.getGameRuleValue(rule);
            if (v != null) {
                rules.put(rule, v);
            }
        }
        rules.put(DIFFICULTY, w.getDifficulty().name());
        return rules;
    }

    @SuppressWarnings("deprecation")
    public static void applyRules(World w, Map<String, String> rules) {
        rules.forEach((rule, value) -> {
            if (rule.equals(DIFFICULTY)) {
                w.setDifficulty(Difficulty.valueOf(value));
            } else if (w.isGameRule(rule) && !value.equals(w.getGameRuleValue(rule))) {
                w.setGameRuleValue(rule, value);
            }
        });
    }

    /** Paper's settings for this world alone, which are in its folder. */
    public static void keepSettings(Path folder, Path keep) throws IOException {
        Path from = folder.resolve(PAPER);
        if (Files.isRegularFile(from)) {
            Files.createDirectories(keep);
            Files.write(keep.resolve(folder.getFileName() + ".yml"), Files.readAllBytes(from));
        }
    }

    /** @param of the name of the world whose settings were kept */
    public static void restoreSettings(Path folder, String of, Path keep, String key) throws IOException {
        Path from = keep.resolve(of + ".yml");
        if (Files.isRegularFile(from)) {
            WorldFiles.mark(folder, key);
            Files.write(folder.resolve(PAPER), Files.readAllBytes(from));
        }
    }
}
