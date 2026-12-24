package com.phoenix.craft.integration;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.config.FeatureFlags;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/**
 * Soft-dependency bridge for PlaceholderAPI. This class intentionally keeps
 * PlaceholderAPI types out of its field/method signatures so it can be loaded
 * safely when PlaceholderAPI is not installed; the expansion class itself is
 * only resolved when PlaceholderAPI is present and the
 * {@code features.placeholderapi.enabled} flag is on.
 *
 * @since 1.2.1
 */
public final class PlaceholderSupport {

    private final PhoenixCraft plugin;
    // me.clip.placeholderapi.expansion.PlaceholderExpansion at runtime.
    private Object expansion;

    public PlaceholderSupport(PhoenixCraft plugin) {
        this.plugin = plugin;
    }

    /** Register / unregister the expansion to match the current environment + flag. */
    public void sync() {
        Plugin papi = Bukkit.getPluginManager().getPlugin("PlaceholderAPI");
        boolean present = papi != null;
        try {
            present = present && papi.isEnabled();
        } catch (Throwable ignored) {
            present = false;
        }
        boolean wanted = present && FeatureFlags.isEnabled(plugin, "placeholderapi");

        if (wanted && expansion == null) {
            try {
                PhoenixCraftExpansion exp = new PhoenixCraftExpansion(plugin);
                if (exp.register()) {
                    expansion = exp;
                    plugin.getLogger().info("PlaceholderAPI expansion registered (identifier: phoenixcraft).");
                } else {
                    plugin.getLogger().warning("PlaceholderAPI expansion could not be registered "
                            + "(identifier already taken or PlaceholderAPI unavailable).");
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Failed to register PlaceholderAPI expansion: " + t);
            }
        } else if (!wanted && expansion != null) {
            try {
                ((me.clip.placeholderapi.expansion.PlaceholderExpansion) expansion).unregister();
                plugin.getLogger().info("PlaceholderAPI expansion unregistered.");
            } catch (Throwable ignored) {
            }
            expansion = null;
        }
    }

    public void unregister() {
        if (expansion == null) return;
        try {
            ((me.clip.placeholderapi.expansion.PlaceholderExpansion) expansion).unregister();
        } catch (Throwable ignored) {
        }
        expansion = null;
    }

    public boolean isRegistered() {
        return expansion != null;
    }
}
