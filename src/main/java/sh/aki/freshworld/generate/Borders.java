package sh.aki.freshworld.generate;

import org.bukkit.Bukkit;
import org.bukkit.World;
import sh.aki.freshworld.config.PluginConfig.With;

/** The edge of a world: the game's own border, or ChunkyBorder's. */
public final class Borders {

    private Borders() {
    }

    /** Whether {@link #set} leaves the border to ChunkyBorder. */
    public static boolean byChunky(With with) {
        return with != With.SERVER && Bukkit.getPluginManager().isPluginEnabled("ChunkyBorder");
    }

    /** ChunkyBorder would keep it for the next world of that name. */
    public static void removeFromChunky(World world) {
        if (Bukkit.getPluginManager().isPluginEnabled("ChunkyBorder")) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "chunky border remove " + world.getName());
        }
    }

    public static void set(World world, int radius, With with) {
        if (byChunky(with)) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "chunky border add " + world.getName() + " square 0 0 " + radius);
        } else {
            world.getWorldBorder().setCenter(0, 0);
            world.getWorldBorder().setSize(radius * 2.0);
        }
    }

    public static boolean missing(With with) {
        return with == With.CHUNKY && !Bukkit.getPluginManager().isPluginEnabled("ChunkyBorder");
    }
}
