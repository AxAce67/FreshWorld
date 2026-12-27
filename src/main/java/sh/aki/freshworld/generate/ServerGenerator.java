package sh.aki.freshworld.generate;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.function.DoubleConsumer;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/**
 * Generates with the server's own means, for servers without Chunky. Goes round the middle in growing squares, one
 * chunk after the other while the server is behind.
 */
public final class ServerGenerator implements Generator {

    /** Chunks asked for at the same time. */
    private static final int AT_ONCE = 24;
    private static final int AT_ONCE_GENTLE = 4;
    private static final double BUSY_MILLIS = 45;

    private final Plugin plugin;
    private final LongSupplier saved;
    private final LongConsumer save;
    private BukkitTask task;
    /** Changes with every start and stop, so that chunks of an earlier run are not counted. */
    private int run;
    private long asked;
    private long finished;
    private int waiting;

    /** @param saved how many chunks were done before a restart, and {@code save} to keep that */
    public ServerGenerator(Plugin plugin, LongSupplier saved, LongConsumer save) {
        this.plugin = plugin;
        this.saved = saved;
        this.save = save;
    }

    @Override
    public void start(World world, int radius, boolean fresh, boolean gentle, DoubleConsumer progress, Runnable done) {
        stop(false);
        int rings = (radius + 15) / 16;
        long total = (2L * rings + 1) * (2L * rings + 1);
        // Those that were under way when it was saved are asked for once more.
        asked = finished = fresh ? 0 : Math.clamp(saved.getAsLong() - AT_ONCE, 0, total);
        waiting = 0;
        int mine = run;
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (finished >= total) {
                stop(false);
                done.run();
                return;
            }
            boolean slow = gentle && !Bukkit.getOnlinePlayers().isEmpty();
            int most = Bukkit.getAverageTickTime() < BUSY_MILLIS ? slow ? AT_ONCE_GENTLE : AT_ONCE : slow ? 0 : 1;
            while (waiting < most && asked < total) {
                int[] at = spiral(asked++);
                waiting++;
                world.getChunkAtAsync(at[0], at[1], true).whenComplete((c, e) -> {
                    if (mine == run) {
                        waiting--;
                        finished++;
                    }
                });
            }
            if (Bukkit.getCurrentTick() % 100 == 0) {
                save.accept(finished);
                progress.accept(100.0 * finished / total);
            }
        }, 1L, 1L);
    }

    @Override
    public void stop(boolean forget) {
        run++;
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** The chunk at that place of a walk around 0, 0 in squares, each finished before the next. */
    static int[] spiral(long index) {
        if (index == 0) {
            return new int[]{0, 0};
        }
        int ring = (int) Math.ceil((Math.sqrt(index + 1) - 1) / 2);
        long side = 2L * ring;
        long along = index - (2L * ring - 1) * (2L * ring - 1);
        int step = (int) (along % side);
        return switch ((int) (along / side)) {
            case 0 -> new int[]{-ring + step, -ring};
            case 1 -> new int[]{ring, -ring + step};
            case 2 -> new int[]{ring - step, ring};
            default -> new int[]{-ring, ring - step};
        };
    }
}
