package sh.aki.freshworld.reset;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StepCommandsTest {

    @Test
    void fillsInTheWorlds() {
        SetState s = new SetState("mine");
        s.season = 4;
        s.seed = -9;
        assertEquals("x mine mine_nether mine_the_end mine 4 -9 {other}",
                StepCommands.fill("x {world} {nether} {end} {set} {season} {seed} {other}", s));
    }
}
