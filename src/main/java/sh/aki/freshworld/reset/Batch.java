package sh.aki.freshworld.reset;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import sh.aki.freshworld.world.Dim;
import sh.aki.freshworld.world.Worlds;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Worlds that are made together, with how far their generation is. */
public final class Batch {

    /** What the names of all of them begin with. */
    public final String name;
    public final long seed;
    /** Which worlds there are and how far each goes; the config may say something else by now. */
    public final Map<Dim, Integer> radius = new EnumMap<>(Dim.class);
    public final Set<Dim> generated = EnumSet.noneOf(Dim.class);
    /** How far the server's own generation got in the world it is at; 0 when it has not begun. */
    public long chunks;
    /** Known only while it runs. */
    Dim generating;
    double percent;

    public Batch(String name, long seed, Map<Dim, Integer> radius) {
        this.name = name;
        this.seed = seed;
        this.radius.putAll(radius);
    }

    /** The same worlds after their folders were renamed. */
    Batch renamed(String to) {
        Batch b = new Batch(to, seed, radius);
        b.generated.addAll(generated);
        // Chunky knows its place only by the old name. It has 1 here and begins again, over what is there already.
        b.chunks = chunks > 1 ? chunks : 0;
        return b;
    }

    static Batch read(String name, ConfigurationSection y) {
        Map<Dim, Integer> radius = new EnumMap<>(Dim.class);
        y.getStringList("worlds").forEach(raw -> Dim.parse(raw)
                .ifPresent(d -> radius.put(d, y.getInt("radius/" + d.name()))));
        Batch b = new Batch(name, y.getLong("seed"), radius);
        y.getStringList("generated").forEach(d -> Dim.parse(d).ifPresent(b.generated::add));
        b.chunks = y.getLong("chunks");
        return b;
    }

    void write(ConfigurationSection y) {
        y.set("seed", seed);
        y.set("worlds", radius.keySet().stream().map(Enum::name).toList());
        radius.forEach((d, blocks) -> y.set("radius/" + d.name(), blocks));
        y.set("generated", generated.stream().map(Enum::name).toList());
        y.set("chunks", chunks);
    }

    public Set<Dim> dims() {
        return radius.keySet();
    }

    public World world(Dim d) {
        return radius.containsKey(d) ? Bukkit.getWorld(d.worldName(name)) : null;
    }

    public List<World> worlds() {
        List<World> all = new ArrayList<>();
        for (Dim d : dims()) {
            World w = world(d);
            if (w != null) {
                all.add(w);
            }
        }
        return all;
    }

    List<Path> folders() {
        return dims().stream().map(d -> Worlds.folder(d.worldName(name))).toList();
    }

    /** Of all its worlds together, 0 to 99. */
    int percent() {
        double total = 0;
        double done = 0;
        for (Map.Entry<Dim, Integer> e : radius.entrySet()) {
            double area = (double) e.getValue() * e.getValue();
            total += area;
            done += generated.contains(e.getKey()) ? area : e.getKey() == generating ? area * percent / 100 : 0;
        }
        return total == 0 ? 0 : (int) Math.min(99, 100 * done / total);
    }
}
