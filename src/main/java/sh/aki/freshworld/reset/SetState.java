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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Where a set of worlds stands. It is on disk before each step, so that a restart goes on from there. */
public final class SetState {

    public enum Phase {
        /** Not made yet; an admin has to say so once. */
        NEW,
        OPEN,
        /** The players leave and the worlds are deleted. */
        CLEARING,
        /** The next worlds, made ahead, get the names of the deleted ones. */
        SWAPPING,
        CREATING,
        GENERATING
    }

    public final String id;
    /** In the mark of every world of the set, and known only here. */
    public String key = UUID.randomUUID().toString();
    public Phase phase = Phase.NEW;
    /** How many times the worlds have been made. */
    public int season;
    /** Milliseconds, or 0 for no reset planned. */
    public long next;
    /** The schedule {@link #next} came from. */
    public String schedule = "";
    public String zone = "";
    /** The worlds players know. Without any before they are made for the first time. */
    public Batch now;
    /** The next worlds, made while players are still in the ones of now, or null. */
    public Batch ahead;
    /** The next worlds are done; they are not loaded any more. */
    public boolean aheadReady;
    /** Whether ChunkyBorder was told of their borders. It keeps them when a world is deleted. */
    public boolean chunkyBorder;
    /** The message on Discord about the reset under way: its id once Discord has answered, and what it is about. */
    public String message;
    public String messageKey;
    /** Game rules to carry over to the next worlds. */
    public final Map<Dim, Map<String, String>> rules = new EnumMap<>(Dim.class);

    public SetState(String id) {
        this.id = id;
        this.now = new Batch(id, 0, Map.of());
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
        s.next = y.getLong("next");
        s.zone = y.getString("schedule-zone", "");
        s.schedule = y.getString("schedule", "");
        s.now = Batch.read(id, y);
        ConfigurationSection next = y.getConfigurationSection("ahead");
        if (next != null) {
            s.ahead = Batch.read(Ahead.name(id), next);
            s.aheadReady = next.getBoolean("ready");
        }
        s.chunkyBorder = y.getBoolean("chunky-border");
        s.message = y.getString("message");
        s.messageKey = y.getString("message-key");
        for (Dim d : Dim.values()) {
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
        y.set("next", next);
        y.set("schedule", schedule);
        y.set("schedule-zone", zone);
        now.write(y);
        if (ahead != null) {
            ConfigurationSection next = y.createSection("ahead");
            ahead.write(next);
            next.set("ready", aheadReady);
        }
        y.set("chunky-border", chunkyBorder);
        y.set("message", message);
        y.set("message-key", messageKey);
        rules.forEach((d, m) -> m.forEach((k, v) -> y.set("rules/" + d.name() + "/" + k, v)));
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, y.saveToString());
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Phase changes only replace batch references. Running generators keep the original batch objects. */
    void commit(Path file, java.util.function.Consumer<SetState> change) throws IOException {
        SetState draft = new SetState(id);
        draft.copyFrom(this);
        change.accept(draft);
        draft.save(file);
        copyFrom(draft);
    }

    private void copyFrom(SetState source) {
        key = source.key;
        phase = source.phase;
        season = source.season;
        next = source.next;
        schedule = source.schedule;
        zone = source.zone;
        now = source.now;
        ahead = source.ahead;
        aheadReady = source.aheadReady;
        chunkyBorder = source.chunkyBorder;
        message = source.message;
        messageKey = source.messageKey;
        rules.clear();
        rules.putAll(source.rules);
    }
}
