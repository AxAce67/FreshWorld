package sh.aki.freshworld.play;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.reset.Resets.Running;
import sh.aki.freshworld.world.Dim;

import java.util.Optional;

/**
 * Portals in a set lead to the other worlds of the same set. The server would take everyone to the main Nether and End.
 */
public final class Portals implements Listener {

    private final FreshWorldPlugin plugin;

    public Portals(FreshWorldPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlayer(PlayerPortalEvent e) {
        Optional<Running> set = plugin.resets().of(e.getFrom().getWorld());
        if (set.isEmpty() || e.getCause() == TeleportCause.END_GATEWAY) {
            return;
        }
        boolean end = e.getCause() == TeleportCause.END_PORTAL;
        Location to = target(set.get(), e.getFrom(), end);
        if (to == null) {
            e.setCancelled(true);
            plugin.messages().send(e.getPlayer(), "portal.none");
            return;
        }
        e.setTo(to);
        if (!end) {
            e.setSearchRadius(to.getWorld().getEnvironment() == World.Environment.NETHER ? 16 : 128);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntity(EntityPortalEvent e) {
        Optional<Running> set = plugin.resets().of(e.getFrom().getWorld());
        if (set.isEmpty() || e.getFrom().getBlock().getType() == Material.END_GATEWAY) {
            return;
        }
        // The block it touched may be the one it stands in or the one below its feet.
        boolean end = e.getFrom().getBlock().getType() == Material.END_PORTAL
                || e.getFrom().getBlock().getRelative(0, -1, 0).getType() == Material.END_PORTAL;
        Location to = target(set.get(), e.getFrom(), end);
        if (to == null) {
            e.setCancelled(true);
        } else {
            e.setTo(to);
        }
    }

    private Location target(Running set, Location from, boolean end) {
        World here = from.getWorld();
        World.Environment env = here.getEnvironment();
        if (end) {
            if (env == World.Environment.THE_END) {
                World normal = set.world(Dim.NORMAL);
                return (normal == null ? Bukkit.getWorlds().getFirst() : normal).getSpawnLocation().add(0.5, 0, 0.5);
            }
            World there = set.world(Dim.THE_END);
            return there == null ? null : Landing.endPlatform(there);
        }
        boolean out = env == World.Environment.NETHER;
        World there = set.world(out ? Dim.NORMAL : Dim.NETHER);
        if (there == null) {
            return null;
        }
        double scale = out ? 8 : 0.125;
        return new Location(there, from.getX() * scale, Math.clamp(from.getY(), there.getMinHeight() + 1.0, there.getMaxHeight() - 1.0),
                from.getZ() * scale, from.getYaw(), from.getPitch());
    }
}
