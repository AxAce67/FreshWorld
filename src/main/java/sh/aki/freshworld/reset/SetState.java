package sh.aki.freshworld.reset;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import sh.aki.freshworld.world.Dim;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Where a set of worlds stands. It is on disk before each step, so that a restart goes on from there. */
public final class SetState {

    public enum Phase {
        /** Not made yet; an admin has to say so once. */
        NEW,
        OPEN,
        /** The players leave and the worlds are deleted. */
        CLEARING,
        CREATING,
        GENERATING
    }

    public final String id;
    /** In the mark of every world of the set, and known only here. */
    public String key = UUID.randomUUID().toString();
    public Phase phase = Phase.NEW;
    /** How many times the worlds have been made. */
    public int season;
    public long seed;
    /** Milliseconds, or 0 for no reset planned. */
    public long next;
    /** The schedule {@link #next} came from. */
    public String schedule = "";
    /** Which worlds there are; the config may ask for others the next time. */
    public final Set<Dim> dims = EnumSet.noneOf(Dim.class);
    /** How far those worlds go; the config may have other numbers by now. */
    public final Map<Dim, Integer> radius = new EnumMap<>(Dim.class);
    /** Whether ChunkyBorder was told of their borders. It keeps them when a world is deleted. */
    public boolean chunkyBorder;
    public final Set<Dim> generated = EnumSet.noneOf(Dim.class);
    /** How far the server's own generation got in the world it is at; 0 when it has not begun. */
    public long chunks;
    /** The message on Discord about the reset under way: its id once Discord has answered, and what it is about. */
    public String message;
    public String messageKey;
    /** Game rules to carry over to the next worlds. */
    public final Map<Dim, Map<String, String>> rules = new EnumMap<>(Dim.class);

    public SetState(String id) {
        this.id = id;
    }

    public static SetState load(String id, Path file) throws IOException {
        SetState s = new SetState(id);
        if (!Files.exists(file)) {
            return s;
        }
        YamlConfiguration y = new YamlConfiguration();
        y.options().pathSeparator('/'); // the names of game rules may have dots
        try {
            y.loadFromString(Files.readString(file));
            s.key = UUID.fromString(y.getString("key", "")).toString();
            s.phase = Phase.valueOf(y.getString("phase", ""));
        } catch (InvalidConfigurationException | IllegalArgumentException e) {
            throw new IOException("damaged: " + file, e);
        }
        s.season = y.getInt("season");
        s.seed = y.getLong("seed");
        s.next = y.getLong("next");
        s.schedule = y.getString("schedule", "");
        s.chunks = y.getLong("chunks");
        y.getStringList("worlds").forEach(d -> Dim.parse(d).ifPresent(s.dims::add));
        y.getStringList("generated").forEach(d -> Dim.parse(d).ifPresent(s.generated::add));
        s.chunkyBorder = y.getBoolean("chunky-border");
        s.message = y.getString("message");
        s.messageKey = y.getString("message-key");
        for (Dim d : Dim.values()) {
            if (y.isInt("radius/" + d.name())) {
                s.radius.put(d, y.getInt("radius/" + d.name()));
            }
            ConfigurationSection rules = y.getConfigurationSection("rules/" + d.name());
            if (rules != null) {
                Map<String, String> m = new LinkedHashMap<>();
                rules.getKeys(false).forEach(k -> m.put(k, rules.getString(k)));
                s.rules.put(d, m);
            }
        }
        return s;
    }

    public void save(Path file) throws IOException {
        YamlConfiguration y = new YamlConfiguration();
        y.options().pathSeparator('/');
        y.set("key", key);
        y.set("phase", phase.name());
        y.set("season", season);
        y.set("seed", seed);
        y.set("next", next);
        y.set("schedule", schedule);
        y.set("chunks", chunks);
        y.set("worlds", dims.stream().map(Enum::name).toList());
        y.set("generated", generated.stream().map(Enum::name).toList());
        radius.forEach((d, blocks) -> y.set("radius/" + d.name(), blocks));
        y.set("chunky-border", chunkyBorder);
        y.set("message", message);
        y.set("message-key", messageKey);
        rules.forEach((d, m) -> m.forEach((k, v) -> y.set("rules/" + d.name() + "/" + k, v)));
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, y.saveToString());
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
