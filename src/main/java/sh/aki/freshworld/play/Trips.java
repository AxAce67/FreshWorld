package sh.aki.freshworld.play;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.reset.Running;
import sh.aki.freshworld.world.Dim;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Moves players into the worlds and back to where they came from. */
public final class Trips {

    private final FreshWorldPlugin plugin;
    /** Where the player was before going in. */
    private final NamespacedKey back;
    private final Map<UUID, BukkitTask> waiting = new HashMap<>();

    public Trips(FreshWorldPlugin plugin) {
        this.plugin = plugin;
        this.back = new NamespacedKey(plugin, "back");
    }

    /** {@code /resource}: moves the player in after a moment of standing still. */
    public void enter(Player p, Running r) {
        if (!r.open() && !p.hasPermission(Gate.BYPASS) || r.main() == null) {
            plugin.gate().tellClosed(p, r);
            return;
        }
        after(p, "go.wait", () -> go(p, r));
    }

    /** Back to where the player came from. */
    public void leave(Player p) {
        after(p, "go.wait-back", () -> p.teleportAsync(before(p)));
    }

    private void after(Player p, String message, Runnable then) {
        quit(p);
        int seconds = plugin.settings().entry().waitSeconds();
        if (seconds == 0 || p.hasPermission(Gate.BYPASS)) {
            then.run();
            return;
        }
        plugin.messages().send(p, message, seconds);
        Location start = p.getLocation();
        double health = p.getHealth();
        int[] left = {seconds * 4};
        waiting.put(p.getUniqueId(), Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            boolean moved = !p.isOnline() || p.isDead() || !p.getWorld().equals(start.getWorld())
                    || p.getLocation().distanceSquared(start) > 0.25 || p.getHealth() < health;
            if (moved || --left[0] <= 0) {
                quit(p);
                if (!moved) {
                    then.run();
                } else if (p.isOnline()) {
                    plugin.messages().send(p, "go.cancelled");
                }
            }
        }, 5L, 5L));
    }

    void go(Player p, Running r) {
        World w = r.main();
        if (w == null) {
            return;
        }
        Dim dim = r.state().dims.iterator().next();
        int radius = r.set().radius().getOrDefault(dim, 64);
        CompletableFuture<Location> place = plugin.settings().entry().random()
                ? Landing.random(w, radius) : CompletableFuture.completedFuture(Landing.onSpawn(w));
        place.thenAccept(at -> {
            if (!p.isOnline() || !(r.open() || p.hasPermission(Gate.BYPASS))) {
                return;
            }
            Location from = p.getLocation();
            if (plugin.resets().of(from.getWorld()).isEmpty()) {
                p.getPersistentDataContainer().set(back, PersistentDataType.STRING, write(from));
            }
            p.teleportAsync(at).thenAccept(ok -> {
                if (ok) {
                    String key = r.state().next == 0 ? "go.done" : "go.done-until";
                    plugin.messages().send(p, key, r.set().name(), plugin.date(r.state().next));
                }
            });
        });
    }

    /** Forgets a trip that has not begun yet. */
    void quit(Player p) {
        BukkitTask t = waiting.remove(p.getUniqueId());
        if (t != null) {
            t.cancel();
        }
    }

    Location before(Player p) {
        Location at = read(p.getPersistentDataContainer().get(back, PersistentDataType.STRING));
        return at == null || plugin.resets().of(at.getWorld()).isPresent() ? home() : at;
    }

    static Location home() {
        return Landing.onSpawn(Bukkit.getWorlds().getFirst());
    }

    private static String write(Location l) {
        return l.getWorld().getUID() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch();
    }

    private static Location read(String s) {
        String[] p = s == null ? new String[0] : s.split(";");
        if (p.length != 6) {
            return null;
        }
        World w = Bukkit.getWorld(UUID.fromString(p[0]));
        return w == null ? null : new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                Float.parseFloat(p[4]), Float.parseFloat(p[5]));
    }
}
