package com.phoenix.craft.update;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.config.FeatureFlags;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Free update notifier (v1.4.0). Uses GitHub's public Releases API
 * ({@code /repos/SudoPH/PhoenixCraft/releases/latest}) — no API key, no paid
 * service, no extra dependency; only Java 21's built-in {@link HttpClient}.
 *
 * <p>Checks asynchronously on startup and every
 * {@code update-checker.check-interval-hours} (default 6h). When a newer
 * stable release exists it logs a console warning with the download URL and
 * optionally reminds {@code phoenixcraft.admin} players on join. Network
 * failures are silent and never affect the server.</p>
 *
 * @since 1.4.0
 */
public class UpdateChecker {

    private final PhoenixCraft plugin;
    private final HttpClient http;
    private volatile BukkitTask task;
    private volatile String latestVersion;
    private volatile String latestUrl;
    private volatile boolean updateAvailable = false;
    private volatile boolean lastCheckOk = false;
    private volatile boolean checking = false;
    private final Set<UUID> joinNotified = ConcurrentHashMap.newKeySet();

    public UpdateChecker(PhoenixCraft plugin) {
        this.plugin = plugin;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        schedule();
        plugin.getLogger().info("UpdateChecker enabled — free GitHub Releases check every "
                + intervalHours() + "h.");
    }

    public boolean isEnabled() {
        return FeatureFlags.isEnabled(plugin, "update-checker")
                && plugin.getConfig().getBoolean("update-checker.enabled", true);
    }

    private long intervalHours() {
        return Math.max(1L, plugin.getConfig().getLong("update-checker.check-interval-hours", 6L));
    }

    /** Reschedule the async periodic check (called from constructor + reload). */
    public void schedule() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (!isEnabled()) return;
        long periodTicks = Math.max(20L * 60L, intervalHours() * 3600L * 20L);
        task = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin, this::checkNow, 60L, periodTicks);
    }

    public void reload() {
        joinNotified.clear();
        schedule();
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    // =====================================================================
    //  Network check (free GitHub Releases API)
    // =====================================================================

    /**
     * Perform one check on the calling thread (the periodic task and
     * {@link #checkAsync(Consumer)} call this off the main thread).
     *
     * @return true when the API was reached and parsed successfully
     */
    public boolean checkNow() {
        if (!isEnabled() || checking) return false;
        checking = true;
        try {
            String apiUrl = sanitizeApiUrl(plugin.getConfig().getString("update-checker.api-url",
                    "https://api.github.com/repos/SudoPH/PhoenixCraft/releases/latest"));
            if (apiUrl == null) {
                lastCheckOk = false;
                return false;
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "PhoenixCraft-UpdateChecker")
                    .header("Accept", "application/vnd.github+json")
                    .GET()
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                lastCheckOk = false;
                return false;
            }
            String body = response.body();
            String tag = sanitizeVersion(extractJsonString(body, "tag_name"));
            if (tag.isEmpty()) {
                lastCheckOk = false;
                return false;
            }
            String url = sanitizeReleaseUrl(extractJsonString(body, "html_url"));
            String current = currentVersion();
            String latest = tag;
            this.latestVersion = latest;
            this.latestUrl = url;
            this.updateAvailable = compareVersions(current, latest) < 0;
            this.lastCheckOk = true;

            if (updateAvailable) {
                Map<String, String> ph = Map.of(
                        "%current%", current,
                        "%latest%", latest,
                        "%url%", url);
                plugin.getLogger().warning(plugin.getMessageManager() != null
                        ? plugin.getMessageManager().getPlainMessage("console-update-available", ph)
                        : "Update available: v" + current + " → v" + latest);
                plugin.getLogger().warning(plugin.getMessageManager() != null
                        ? plugin.getMessageManager().getPlainMessage("console-update-download", ph)
                        : "Download: " + url);
            }
            return true;
        } catch (Throwable t) {
            // Offline / GitHub unreachable / rate-limited — never bother the server.
            lastCheckOk = false;
            plugin.getLogger().fine("Update check failed: " + t);
            return false;
        } finally {
            checking = false;
        }
    }

    /** Run a check off the main thread, then call {@code callback} on the main thread. */
    public void checkAsync(Consumer<Boolean> callback) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean ok = checkNow();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (callback != null) callback.accept(ok);
            });
        });
    }

    // =====================================================================
    //  Notifications / state
    // =====================================================================

    /** Remind an admin once per session on join when an update is known to be available. */
    public void notifyAdminOnJoin(Player player) {
        if (player == null || !isEnabled() || !updateAvailable || !lastCheckOk) return;
        if (!plugin.getConfig().getBoolean("update-checker.notify-admins-on-join", true)) return;
        if (!player.hasPermission("phoenixcraft.admin")) return;
        if (!joinNotified.add(player.getUniqueId())) return;
        Map<String, String> ph = Map.of(
                "%current%", currentVersion(),
                "%latest%", latestVersion == null ? "?" : latestVersion,
                "%url%", latestUrl == null ? "" : latestUrl);
        player.sendMessage(plugin.getMessageManager().getMessage("update-available-admin", true, ph));
    }

    public void clearJoinNotice(UUID uuid) {
        if (uuid != null) joinNotified.remove(uuid);
    }

    public boolean isUpdateAvailable() { return updateAvailable; }
    public boolean wasLastCheckSuccessful() { return lastCheckOk; }
    public String getLatestVersion() { return latestVersion; }
    public String getLatestUrl() { return latestUrl; }

    private String currentVersion() {
        try {
            return sanitizeVersion(plugin.getPluginMeta().getVersion());
        } catch (Throwable t) {
            return sanitizeVersion(plugin.getDescription().getVersion());
        }
    }

    // =====================================================================
    //  Pure helpers (unit-tested)
    // =====================================================================

    /**
     * Only allow the official GitHub Releases API over HTTPS — never lets a
     * modified config (or anything else) point the server-side fetch at
     * arbitrary hosts (no SSRF / plaintext / localhost endpoints).
     */
    static String sanitizeApiUrl(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            URI uri = URI.create(raw.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme())) return null;
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (!(host.equals("api.github.com") || host.equals("github.com") || host.endsWith(".github.com"))) {
                return null;
            }
            String path = uri.getPath() == null ? "" : uri.getPath();
            if (!path.startsWith("/repos/SudoPH/PhoenixCraft/")) return null;
            return uri.toASCIIString();
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Sanitize a release URL before it is logged or embedded into a
     * {@code <click:open_url:'...'>} tag: HTTPS GitHub hosts only, no quotes,
     * angle brackets, whitespace or control characters. Invalid URLs fall
     * back to the fixed PhoenixCraft releases page.
     */
    static String sanitizeReleaseUrl(String raw) {
        final String fallback = "https://github.com/SudoPH/PhoenixCraft/releases";
        if (raw == null || raw.isBlank()) return fallback;
        String cleaned = raw.trim();
        if (cleaned.length() > 300) return fallback;
        for (int i = 0; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            if (c < 0x21 || c == '\'' || c == '"' || c == '<' || c == '>' || c == '`' || c == '\\') {
                return fallback;
            }
        }
        try {
            URI uri = URI.create(cleaned);
            if (!"https".equalsIgnoreCase(uri.getScheme())) return fallback;
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (!(host.equals("github.com") || host.equals("www.github.com"))) return fallback;
            if (!(uri.getPath() != null && uri.getPath().startsWith("/SudoPH/PhoenixCraft/"))) return fallback;
            return uri.toASCIIString();
        } catch (Throwable t) {
            return fallback;
        }
    }

    /**
     * Keep only safe version characters (must start with a digit;
     * letters/digits/._+-, max 32 chars). MiniMessage-like tags are stripped
     * first so markup can never leak into logs or chat placeholders.
     */
    static String sanitizeVersion(String raw) {
        if (raw == null) return "";
        String v = normalizeVersion(raw.replaceAll("<[^>]*>", ""));
        v = v.replaceAll("\\s+", "");
        if (v.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length() && sb.length() < 32; i++) {
            char c = v.charAt(i);
            if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'z')
                    || c == '.' || c == '_' || c == '-' || c == '+') {
                sb.append(c);
            }
        }
        if (sb.length() == 0 || sb.charAt(0) < '0' || sb.charAt(0) > '9') return "";
        return sb.toString();
    }

    static String extractJsonString(String json, String field) {
        if (json == null || field == null) return null;
        Pattern p = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"([^\"]+)\"");
        Matcher m = p.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    public static String normalizeVersion(String version) {
        if (version == null) return "";
        String v = version.trim();
        if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        return v.toLowerCase(Locale.ROOT);
    }

    private static int[] numericParts(String version) {
        String v = normalizeVersion(version);
        int cut = v.length();
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c == '-' || c == '+') { cut = i; break; }
        }
        String core = v.substring(0, cut);
        String[] parts = core.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String digits = parts[i].replaceAll("[^0-9]", "");
            try {
                out[i] = digits.isEmpty() ? 0 : Integer.parseInt(digits);
            } catch (NumberFormatException e) {
                out[i] = 0;
            }
        }
        return out;
    }

    private static boolean hasPreRelease(String version) {
        String v = normalizeVersion(version);
        return v.contains("-");
    }

    /**
     * Compare two version strings numerically ({@code 1.10.0 > 1.9.9}); a
     * pre-release suffix ({@code -beta}) sorts before the plain release.
     *
     * @return negative when {@code a < b}, 0 when equal, positive when {@code a > b}
     */
    public static int compareVersions(String a, String b) {
        int[] pa = numericParts(a);
        int[] pb = numericParts(b);
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length ? pa[i] : 0;
            int vb = i < pb.length ? pb[i] : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        boolean preA = hasPreRelease(a);
        boolean preB = hasPreRelease(b);
        if (preA != preB) return preA ? -1 : 1;
        return 0;
    }
}
