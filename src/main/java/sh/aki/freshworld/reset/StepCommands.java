package sh.aki.freshworld.reset;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import sh.aki.freshworld.world.Dim;

import java.util.List;

/** Runs the commands of the config on the console. One that fails does not hold up the reset. */
final class StepCommands {

    private StepCommands() {
    }

    static void run(Plugin plugin, SetState set, List<String> commands) {
        for (String raw : commands) {
            String c = fill(raw, set);
            try {
                if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c)) {
                    plugin.getLogger().warning("config.yml, commands: there is no command /" + c);
                }
            } catch (RuntimeException e) {
                plugin.getLogger().warning("config.yml, commands: /" + c + " failed: " + e);
            }
        }
    }

    static String fill(String command, SetState set) {
        return command.replace("{set}", set.id)
                .replace("{world}", Dim.NORMAL.worldName(set.id))
                .replace("{nether}", Dim.NETHER.worldName(set.id))
                .replace("{end}", Dim.THE_END.worldName(set.id))
                .replace("{season}", Integer.toString(set.season))
                .replace("{seed}", Long.toString(set.now.seed));
    }
}
