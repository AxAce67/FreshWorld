package sh.aki.freshworld.reset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sh.aki.freshworld.world.Dim;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SetStateTest {

    @TempDir
    Path dir;

    @Test
    void comesBackAsItWas() throws IOException {
        SetState s = new SetState("resource");
        s.phase = SetState.Phase.GENERATING;
        s.season = 3;
        s.seed = Long.MIN_VALUE + 7;
        s.next = 1_800_000_000_123L;
        s.schedule = "every monday 04:00";
        s.dims.add(Dim.NORMAL);
        s.dims.add(Dim.THE_END);
        s.generated.add(Dim.NORMAL);
        s.radius.put(Dim.NORMAL, 2000);
        s.radius.put(Dim.THE_END, 500);
        s.chunkyBorder = true;
        s.message = "1234567890123456789";
        s.messageKey = "discord.closing";
        s.chunks = 99;
        s.rules.put(Dim.NORMAL, Map.of("keepInventory", "true", "minecraft:spawn.mobs", "false"));
        Path f = dir.resolve("data/resource.yml");
        s.save(f);
        SetState b = SetState.load("resource", f);
        assertEquals(s.key, b.key);
        assertEquals(s.phase, b.phase);
        assertEquals(3, b.season);
        assertEquals(s.seed, b.seed);
        assertEquals(s.next, b.next);
        assertEquals(s.schedule, b.schedule);
        assertEquals(s.dims, b.dims);
        assertEquals(s.generated, b.generated);
        assertEquals(s.radius, b.radius);
        assertEquals(s.chunkyBorder, b.chunkyBorder);
        assertEquals(s.message, b.message);
        assertEquals(s.messageKey, b.messageKey);
        assertEquals(99, b.chunks);
        assertEquals(s.rules, b.rules);
    }

    /** Without its key the worlds could not be told from others, so a damaged file is not taken for a new one. */
    @Test
    void aDamagedFileIsAnError() throws IOException {
        Path f = dir.resolve("a.yml");
        for (String text : new String[]{"", "phase: OPEN", "key: x\nphase: OPEN", "{{{"}) {
            Files.writeString(f, text);
            assertThrows(IOException.class, () -> SetState.load("a", f), text);
        }
    }
}
