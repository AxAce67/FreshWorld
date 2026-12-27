package sh.aki.freshworld.reset;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StepCommandsTest {

    @Test
    void fillsInTheWorlds() {
        SetState s = new SetState("mine");
        s.season = 4;
        s.now = new Batch("mine", -9, Map.of());
        assertEquals("x mine mine_nether mine_the_end mine 4 -9 {other}",
                StepCommands.fill("x {world} {nether} {end} {set} {season} {seed} {other}", s));
    }
}
