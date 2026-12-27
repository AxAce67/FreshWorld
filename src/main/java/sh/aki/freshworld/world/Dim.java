package sh.aki.freshworld.world;

import org.bukkit.World;

import java.util.Locale;
import java.util.Optional;

/** The three kinds of world a set can have. Their names follow the server's own: x, x_nether and x_the_end. */
public enum Dim {
    NORMAL("", World.Environment.NORMAL),
    NETHER("_nether", World.Environment.NETHER),
    THE_END("_the_end", World.Environment.THE_END);

    private final String suffix;
    private final World.Environment environment;

    Dim(String suffix, World.Environment environment) {
        this.suffix = suffix;
        this.environment = environment;
    }

    public String worldName(String set) {
        return set + suffix;
    }

    public World.Environment environment() {
        return environment;
    }

    public static Optional<Dim> parse(String raw) {
        return switch (raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT)) {
            case "normal", "overworld" -> Optional.of(NORMAL);
            case "nether", "the_nether" -> Optional.of(NETHER);
            case "the_end", "end" -> Optional.of(THE_END);
            default -> Optional.empty();
        };
    }
}
