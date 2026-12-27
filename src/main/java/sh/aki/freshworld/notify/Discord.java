package sh.aki.freshworld.notify;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.config.PluginConfig;
import sh.aki.freshworld.i18n.Messages;
import sh.aki.freshworld.reset.Resets.Running;
import sh.aki.freshworld.reset.SetState.Phase;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Posts to a Discord channel through a webhook. The address lets anyone post there, so it never shows in a log or a
 * message.
 */
public final class Discord {

    enum Color {
        GREEN(0x3BA55D), YELLOW(0xE0A526), RED(0xD83C3E), GRAY(0x8A8F98);

        private final int rgb;

        Color(int rgb) {
            this.rgb = rgb;
        }
    }

    /** Seconds between two changes of the message with the progress. */
    private static final int PROGRESS_EVERY = 60;
    private static final int TRIES = 4;

    private final FreshWorldPlugin plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    /** The message of a reset that is under way, which is changed instead of posting new ones. */
    private final Map<String, Followed> followed = new HashMap<>();
    /** One request after the other, so that messages keep their order. */
    private CompletableFuture<Void> last = CompletableFuture.completedFuture(null);
    private int seconds;

    private static final class Followed {
        private final String key;
        private String message;
        private String shown = "";

        private Followed(String key) {
            this.key = key;
        }
    }

    public Discord(FreshWorldPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean off() {
        return plugin.settings().discord().webhook().isEmpty();
    }

    void post(Color color, boolean mention, String key, Object... args) {
        if (!off()) {
            send("POST", "", body(color, mention, key, args), r -> {
            });
        }
    }

    /** Posts that a reset began, in a message that {@link #tick} keeps up to date. */
    void follow(Running r, String key) {
        if (off()) {
            return;
        }
        Followed f = new Followed(key);
        followed.put(r.state().id, f);
        send("POST", "?wait=true", body(Color.GRAY, false, key, r.set().name(), step(r)), answer ->
                f.message = JsonParser.parseString(answer).getAsJsonObject().get("id").getAsString());
        f.shown = step(r);
    }

    void finish(Running r) {
        Followed f = followed.remove(r.state().id);
        if (f != null && f.message != null && !off()) {
            send("PATCH", "/messages/" + f.message, body(Color.GRAY, false, f.key, r.set().name(),
                    text("discord.step-done")), a -> {
            });
        }
    }

    /** Called every second. */
    public void tick() {
        if (++seconds % PROGRESS_EVERY != 0 || off() || !plugin.settings().discord().progress()) {
            return;
        }
        for (Running r : plugin.resets().all()) {
            Followed f = followed.get(r.state().id);
            String step = step(r);
            if (f != null && f.message != null && !step.equals(f.shown)) {
                f.shown = step;
                send("PATCH", "/messages/" + f.message, body(Color.GRAY, false, f.key, r.set().name(), step), a -> {
                });
            }
        }
    }

    /** {@code /freshworld discord}: says afterwards whether it arrived. */
    public CompletableFuture<Boolean> test() {
        return off() ? CompletableFuture.completedFuture(false)
                : send("POST", "", body(Color.GRAY, false, "discord.test"), r -> {
                });
    }

    private String step(Running r) {
        return r.state().phase == Phase.GENERATING ? text("discord.step-generating", r.percent()) : text("discord.step-making");
    }

    private String text(String key, Object... args) {
        Messages m = plugin.messages();
        return m.plain(plugin.settings().discord().language(), key, args);
    }

    private String body(Color color, boolean mention, String key, Object... args) {
        PluginConfig.Discord d = plugin.settings().discord();
        JsonObject embed = new JsonObject();
        embed.addProperty("title", text(key + ".title", args));
        embed.addProperty("description", text(key + ".text", args));
        embed.addProperty("color", color.rgb);
        JsonArray embeds = new JsonArray();
        embeds.add(embed);
        JsonObject all = new JsonObject();
        JsonArray parse = new JsonArray();
        if (mention && !d.mention().isEmpty()) {
            all.addProperty("content", d.mention());
            parse.add(d.mention().startsWith("<@&") ? "roles" : "everyone");
        }
        JsonObject allowed = new JsonObject();
        allowed.add("parse", parse);
        all.add("allowed_mentions", allowed);
        all.add("embeds", embeds);
        return all.toString();
    }

    private synchronized CompletableFuture<Boolean> send(String method, String path, String json, Consumer<String> answer) {
        String base = System.getProperty("freshworld.discord", plugin.settings().discord().webhook());
        CompletableFuture<Boolean> sent = last.thenCompose(x -> attempt(method, base + path, json, answer, 1));
        last = sent.handle((ok, e) -> null);
        return sent;
    }

    private CompletableFuture<Boolean> attempt(String method, String url, String json, Consumer<String> answer, int n) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json").header("User-Agent", "FreshWorld")
                .method(method, HttpRequest.BodyPublishers.ofString(json)).build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).handle((r, e) -> {
            int status = r == null ? 0 : r.statusCode();
            if (status >= 200 && status < 300) {
                if (!r.body().isEmpty() && plugin.isEnabled()) {
                    Bukkit.getScheduler().runTask(plugin, () -> answer.accept(r.body()));
                }
                return CompletableFuture.completedFuture(true);
            }
            boolean later = status == 0 || status == 429 || status >= 500;
            if (later && n < TRIES && plugin.isEnabled()) {
                long wait = status == 429 ? r.headers().firstValue("Retry-After").map(Discord::wait).orElse(5L) : 5L * n;
                return CompletableFuture.supplyAsync(() -> null, CompletableFuture.delayedExecutor(wait, TimeUnit.SECONDS))
                        .thenCompose(x -> attempt(method, url, json, answer, n + 1));
            }
            plugin.getLogger().warning("Discord did not take a message (" + (status == 0 ? "no connection" : "status " + status)
                    + (List.of(401, 403, 404).contains(status) ? ", is the webhook still there?" : "") + ")");
            return CompletableFuture.completedFuture(false);
        }).thenCompose(f -> f);
    }

    private static long wait(String retryAfter) {
        try {
            return Math.clamp((long) Math.ceil(Double.parseDouble(retryAfter)), 1, 120);
        } catch (NumberFormatException e) {
            return 5;
        }
    }
}
