package sh.aki.freshworld.generate;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerGeneratorTest {

    /** Every chunk of the square once, the inner ones first. */
    @Test
    void theWalkCoversTheSquare() {
        for (int rings = 0; rings < 40; rings++) {
            Set<Long> seen = new HashSet<>();
            long total = (2L * rings + 1) * (2L * rings + 1);
            for (long i = 0; i < total; i++) {
                int[] at = ServerGenerator.spiral(i);
                assertTrue(Math.max(Math.abs(at[0]), Math.abs(at[1])) <= rings, rings + " " + i);
                seen.add((long) at[0] << 32 | at[1] & 0xffffffffL);
            }
            assertEquals(total, seen.size());
        }
    }
}
