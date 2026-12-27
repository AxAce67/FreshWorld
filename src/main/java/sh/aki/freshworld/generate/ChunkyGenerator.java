package sh.aki.freshworld.generate;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.popcraft.chunky.api.ChunkyAPI;

import java.util.function.DoubleConsumer;

/** Has Chunky generate the world. */
public final class ChunkyGenerator implements Generator {

    private final Plugin plugin;
    private final ChunkyAPI chunky;
    private String world;
    /** What newer versions of Chunky call it: {@code minecraft:resource}. */
    private String key;
    private DoubleConsumer progress;
    private Runnable done;

    private ChunkyGenerator(Plugin plugin, ChunkyAPI chunky) {
        this.plugin = plugin;
        this.chunky = chunky;
        // Not the event for a completed task: since Chunky 1.5 that one also comes when a task is paused or cancelled.
        chunky.onGenerationProgress(e -> {
            String name = e.world();
            float percent = e.progress();
            boolean complete = e.complete();
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> hear(name, percent, complete));
            }
        });
    }

    /** Null when Chunky is not there. */
    public static Generator find(Plugin plugin) {
        ChunkyAPI api = Bukkit.getServicesManager().load(ChunkyAPI.class);
        return api == null ? null : new ChunkyGenerator(plugin, api);
    }

    private void hear(String name, float percent, boolean complete) {
        if (world == null || !name.equals(world) && !name.equals(key)) {
            return;
        }
        if (!complete) {
            progress.accept(percent);
            return;
        }
        Runnable then = done;
        world = null;
        then.run();
    }

    @Override
    public void start(World w, int radius, boolean fresh, boolean gentle, DoubleConsumer progress, Runnable done) {
        this.world = w.getName();
        this.key = w.getKey().toString();
        this.progress = progress;
        this.done = done;
        if (fresh) {
            chunky.cancelTask(world); // of the world that had this name before
        } else if (chunky.isRunning(world) || chunky.continueTask(world)) {
            return;
        }
        if (!chunky.startTask(world, "square", 0, 0, radius, radius, "concentric")) {
            throw new IllegalStateException("Chunky did not start with " + world);
        }
    }

    @Override
    public void stop(boolean forget) {
        if (world != null) {
            if (forget) {
                chunky.cancelTask(world);
            } else {
                chunky.pauseTask(world);
            }
        }
        world = null;
    }
}
