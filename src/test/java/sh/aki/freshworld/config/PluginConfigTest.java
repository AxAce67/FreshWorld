package sh.aki.freshworld.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import sh.aki.freshworld.world.Dim;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginConfigTest {

    private static PluginConfig parse(String yaml) throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(yaml);
        return PluginConfig.parse(y);
    }

    @Test
    void theShippedConfigIsRight() throws IOException, InvalidConfigurationException {
        PluginConfig c = parse(Files.readString(Path.of("src/main/resources/config.yml")));
        assertEquals(List.of(), c.problems());
        PluginConfig.WorldSet s = c.sets().get("resource");
        assertEquals("resource", s.name());
        assertEquals(2000, s.radius().get(Dim.NORMAL));
        assertEquals(1000, s.radius().get(Dim.NETHER));
        assertEquals(List.of(86400L, 3600L, 600L, 60L), c.warnings());
        assertFalse(c.entry().onJoin());
    }

    /** A schedule that cannot be read must not lead to a reset at some other time. */
    @Test
    void aWrongScheduleMeansNever() throws InvalidConfigurationException {
        PluginConfig c = parse("worlds: {a: {schedule: every moonday 04:00}}");
        assertEquals(new Schedule.Never(), c.sets().get("a").schedule());
        assertEquals(1, c.problems().size());
    }

    @Test
    void twoSetsCannotShareAWorld() throws InvalidConfigurationException {
        PluginConfig c = parse("worlds: {a: {}, a_nether: {dimensions: [normal]}, 'B d': {}}");
        assertEquals(Set.of("a"), c.sets().keySet());
        assertEquals(2, c.problems().size());
    }

    /** The address of a webhook is a secret: a wrong one is not repeated in the log. */
    @Test
    void onlyDiscordGetsMessages() throws InvalidConfigurationException {
        String right = "https://discord.com/api/webhooks/123/abc-DEF_1";
        assertEquals(right, parse("worlds: {a: {}}\ndiscord: {webhook: '" + right + "'}").discord().webhook());
        PluginConfig c = parse("worlds: {a: {}}\ndiscord: {webhook: 'https://example.com/api/webhooks/123/secret'}");
        assertEquals("", c.discord().webhook());
        assertFalse(c.problems().toString().contains("secret"));
    }

    @Test
    void worldsMadeAheadNeedTheirNamesAndTheTerrain() throws InvalidConfigurationException {
        PluginConfig c = parse("worlds: {a: {prepare-ahead: 6h}, a_next: {dimensions: [normal]}, b: {prepare-ahead: 1d, pregenerate: false}}");
        assertEquals(Set.of("a", "b"), c.sets().keySet());
        assertEquals(6 * 3600, c.sets().get("a").prepareAhead());
        assertEquals(0, c.sets().get("b").prepareAhead());
        assertEquals(2, c.problems().size());
    }

    @Test
    void seedsMayBeNegative() throws InvalidConfigurationException {
        PluginConfig c = parse("worlds: {a: {seeds: [5, -7, x]}}");
        assertEquals(List.of(5L, -7L), c.sets().get("a").seeds());
        assertTrue(c.problems().getFirst().contains("x"));
    }
}
