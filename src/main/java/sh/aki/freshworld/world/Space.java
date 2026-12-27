package sh.aki.freshworld.world;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Whether the disk has room for worlds, before anything is deleted for them. */
public final class Space {

    /** A world of 95,000 chunks in the overworld, the Nether and the End took 900 MB. */
    private static final long BYTES_PER_CHUNK = 10_000;
    /** For all else the server writes in the meantime. */
    private static final long RESERVE = 256L << 20;
    /** For the bot test, which cannot fill the disk. */
    private static final Long TEST = Long.getLong("freshworld.free");

    private Space() {
    }

    /** Roughly what generating all of it takes. */
    public static long needed(Map<Dim, Integer> radius) {
        return RESERVE + BYTES_PER_CHUNK * radius.values().stream().mapToLong(r -> {
            long side = 2L * ((r + 15) / 16) + 1;
            return side * side;
        }).sum();
    }

    public static long free(Path folder) throws IOException {
        return TEST != null ? TEST : Files.getFileStore(folder).getUsableSpace();
    }

    public static long size(List<Path> folders) throws IOException {
        long all = 0;
        for (Path f : folders) {
            if (Files.isDirectory(f)) {
                try (Stream<Path> files = Files.walk(f)) {
                    all += files.mapToLong(p -> p.toFile().length()).sum();
                } catch (UncheckedIOException e) {
                    throw e.getCause();
                }
            }
        }
        return all;
    }

    public static String text(long bytes) {
        return bytes < 10_000_000_000L ? bytes / 1_000_000 + " MB" : bytes / 1_000_000_000 + " GB";
    }
}
