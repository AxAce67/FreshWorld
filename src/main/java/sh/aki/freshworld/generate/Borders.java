package sh.aki.freshworld.generate;

import org.bukkit.Bukkit;
import org.bukkit.World;
import sh.aki.freshworld.config.PluginConfig.With;

/** The edge of a world: the game's own border, or ChunkyBorder's. */
public final class Borders {

    private Borders() {
    }

    public static void set(World world, int radius, With with) {
        boolean chunky = with != With.SERVER && Bukkit.getPluginManager().isPluginEnabled("ChunkyBorder");
        if (chunky) {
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
