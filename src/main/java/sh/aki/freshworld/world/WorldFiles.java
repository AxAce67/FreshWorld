package sh.aki.freshworld.world;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Collection;

/**
 * The folders of the worlds. A folder is only ever deleted when it holds the mark this plugin put there, with the key
 * of the set it belongs to, so that a world made by anyone else cannot be lost to a wrong name in the config.
 */
public final class WorldFiles {

    public static final String MARK = "freshworld.txt";
    private static final String NOTE = "This world is deleted and made again by FreshWorld. Do not build here.\nkey=";

    private WorldFiles() {
    }

    /**
     * Where the server keeps a world of that name: next to the main world, or since Minecraft 26.1 with the main
     * world's dimensions.
     */
    public static Path folder(Path container, Path mainWorld, String name) {
        Path main = mainWorld.toAbsolutePath().normalize();
        Path parent = main.getParent();
        boolean nested = parent != null && parent.endsWith(Path.of("dimensions", "minecraft"));
        return (nested ? parent : container.toAbsolutePath().normalize()).resolve(name);
    }

    /** Whether nothing is there, or only what this set may delete. */
    public static boolean free(Path folder, String key) {
        return !Files.exists(folder, LinkOption.NOFOLLOW_LINKS) || marked(folder, key);
    }

    public static boolean marked(Path folder, String key) {
        try {
            return Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)
                    && Files.readString(folder.resolve(MARK)).equals(NOTE + key + "\n");
        } catch (IOException e) {
            return false;
        }
    }

    /** Before the server makes the world, so that a crash in between leaves no folder without a mark. */
    public static void mark(Path folder, String key) throws IOException {
        if (!free(folder, key)) {
            throw new IOException("there is already another world in " + folder);
        }
        Files.createDirectories(folder);
        Files.writeString(folder.resolve(MARK), NOTE + key + "\n", StandardCharsets.UTF_8);
    }

    /** Gives a world made by this set another name. Done already if there was a crash after it. */
    public static void rename(Path from, Path to, String key) throws IOException {
        if (!marked(from, key)) {
            if (marked(to, key)) {
                return;
            }
            throw new IOException("missing: " + from);
        }
        if (Files.exists(to, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("there is already a world in " + to);
        }
        Files.move(from, to);
    }

    /**
     * Deletes a world folder with everything in it. The mark goes last, so that it can be tried again after a crash.
     *
     * @param inUse the folders of all loaded worlds
     */
    public static void delete(Path folder, String key, Collection<Path> inUse) throws IOException {
        if (!Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        if (!marked(folder, key)) {
            throw new IOException("not deleted, FreshWorld did not make it: " + folder);
        }
        Path real = folder.toRealPath();
        for (Path p : inUse) {
            Path used = Files.exists(p) ? p.toRealPath() : p.toAbsolutePath().normalize();
            if (used.startsWith(real)) {
                throw new IOException("not deleted, a loaded world is in it: " + folder);
            }
        }
        Path mark = folder.resolve(MARK);
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
                if (!file.equals(mark)) {
                    Files.deleteIfExists(file);
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException e) throws IOException {
                if (e != null) {
                    throw e;
                }
                if (!dir.equals(folder)) {
                    Files.deleteIfExists(dir);
                }
                return FileVisitResult.CONTINUE;
            }
        });
        Files.deleteIfExists(mark);
        Files.deleteIfExists(folder);
    }
}
