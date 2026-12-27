package sh.aki.freshworld.play;

import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

/** Finds places to stand on: firm ground, room for a player, nothing that hurts. */
public final class Landing {

    private static final int TRIES = 24;
    private static final Set<Material> HURTS = EnumSet.of(Material.MAGMA_BLOCK, Material.CACTUS, Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE, Material.POINTED_DRIPSTONE, Material.SWEET_BERRY_BUSH, Material.FIRE, Material.SOUL_FIRE,
            Material.LAVA, Material.WATER, Material.POWDER_SNOW, Material.COBWEB, Material.WITHER_ROSE,
            Material.NETHER_PORTAL, Material.END_PORTAL);

    private Landing() {
    }

    static Location onSpawn(World w) {
        return w.getSpawnLocation().add(0.5, 0, 0.5);
    }

    /** The place to arrive at in a new world, as near to the middle as there is one, but at most {@code radius} away. */
    public static CompletableFuture<Location> spawn(World w, int radius) {
        return find(w, inside(radius), true, 0);
    }

    /** Anywhere in the world up to {@code radius} from the middle. */
    public static CompletableFuture<Location> random(World w, int radius) {
        return find(w, inside(radius), false, 0);
    }

    /** Not right at the border. */
    private static int inside(int radius) {
        return Math.max(8, Math.min(radius - 8, (int) (radius * 0.9)));
    }

    private static CompletableFuture<Location> find(World w, int most, boolean near, int tried) {
        if (tried >= TRIES) {
            return platform(w);
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        // The main island of the End is about 100 wide. Looking for the spawn goes further out each time.
        int far = Math.min(most, w.getEnvironment() == World.Environment.THE_END ? 60 : near ? 32 * (tried + 1) : most);
        int x = 0;
        int z = 0;
        for (int i = 0; i < 40; i++) {
            // Asking for the biome makes no terrain, so the sea is left out here and not after a chunk was made for it.
            int reach = near ? Math.min(most, far + i * 16) : far;
            x = random.nextInt(-reach, reach + 1);
            z = random.nextInt(-reach, reach + 1);
            if (w.getEnvironment() != World.Environment.NORMAL || !water(w, x, z)) {
                break;
            }
        }
        return w.getChunkAtAsync(x >> 4, z >> 4, true).thenCompose(chunk -> {
            Location at = inChunk(chunk);
            return at != null ? CompletableFuture.completedFuture(at) : find(w, most, near, tried + 1);
        });
    }

    private static boolean water(World w, int x, int z) {
        // As Keyed, since biomes were an enum in the oldest supported version and no longer are.
        String biome = ((Keyed) w.getComputedBiome(x, w.getSeaLevel(), z)).getKey().getKey();
        return biome.contains("ocean") || biome.contains("river");
    }

    private static Location inChunk(Chunk chunk) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 12; i++) {
            Location at = column(chunk, random.nextInt(16), random.nextInt(16));
            if (at != null) {
                return at;
            }
        }
        return null;
    }

    private static Location column(Chunk chunk, int x, int z) {
        World w = chunk.getWorld();
        if (w.getEnvironment() == World.Environment.NETHER) {
            // From below the roof down: the highest block of the Nether is the roof itself.
            for (int y = 100; y > 31; y--) {
                if (stands(chunk.getBlock(x, y, z))) {
                    return above(chunk.getBlock(x, y, z));
                }
            }
            return null;
        }
        Block ground = w.getHighestBlockAt((chunk.getX() << 4) + x, (chunk.getZ() << 4) + z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        return ground.getY() > w.getMinHeight() && stands(ground) ? above(ground) : null;
    }

    private static boolean stands(Block ground) {
        return ground.getType().isSolid() && ground.getType().isOccluding() && !HURTS.contains(ground.getType())
                && room(ground.getRelative(0, 1, 0)) && room(ground.getRelative(0, 2, 0));
    }

    private static boolean room(Block b) {
        return b.isPassable() && !b.isLiquid() && !HURTS.contains(b.getType());
    }

    private static Location above(Block ground) {
        return ground.getLocation().add(0.5, 1, 0.5);
    }

    /** All sea, or all lava: a few blocks to stand on in the middle. */
    private static CompletableFuture<Location> platform(World w) {
        return w.getChunkAtAsync(0, 0, true).thenApply(c -> {
            int y = w.getEnvironment() == World.Environment.NETHER ? 64
                    : Math.max(w.getMinHeight() + 1, w.getHighestBlockYAt(8, 8));
            floor(w, 8, y, 8, 1, Material.STONE);
            return new Location(w, 8.5, y + 1, 8.5);
        });
    }

    /** The obsidian that travellers to the End arrive on, as the game makes it. */
    static Location endPlatform(World end) {
        floor(end, 100, 48, 0, 2, Material.OBSIDIAN);
        return new Location(end, 100.5, 49, 0.5, 90, 0);
    }

    private static void floor(World w, int x, int y, int z, int half, Material m) {
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                w.getBlockAt(x + dx, y, z + dz).setType(m);
                for (int dy = 1; dy <= 3; dy++) {
                    w.getBlockAt(x + dx, y + dy, z + dz).setType(Material.AIR);
                }
            }
        }
    }
}
