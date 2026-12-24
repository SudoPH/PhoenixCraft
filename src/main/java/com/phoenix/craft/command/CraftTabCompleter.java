package com.phoenix.craft.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CraftTabCompleter implements TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of(
            "rods", "rod", "baits", "bait", "stats", "achievements",
            "search", "recipes", "craftbook", "rent", "blackmarket",
            "table", "queue", "coop", "orders", "spec", "tree", "seasons", "commissions", "events", "sell", "help");

    private static final List<String> QUEUE_ACTIONS = List.of(
            "add", "cancel", "pause", "resume", "repeat", "reorder");
    private static final List<String> COMMISSION_ACTIONS = List.of(
            "list", "post", "cancel", "claim", "abandon");
    private static final List<String> SEASON_METRICS = List.of("xp", "crafts", "criticals");
    private static final List<String> COOP_ACTIONS = List.of("host", "join", "contribute", "craft", "cancel", "leave");

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                       @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("phoenixcraft.use") && !sender.hasPermission("phoenixcraft.admin")) {
            return List.of();
        }
        if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> pool = switch (args[0].toLowerCase(Locale.ROOT)) {
                case "queue", "kuyruk" -> QUEUE_ACTIONS;
                case "coop", "ortak" -> COOP_ACTIONS;
                case "commissions", "commission", "komisyon" -> COMMISSION_ACTIONS;
                case "seasons", "season", "sezon" -> SEASON_METRICS;
                default -> List.of();
            };
            List<String> out = new ArrayList<>();
            for (String a : pool) if (a.startsWith(prefix)) out.add(a);
            return out;
        }
        if (args.length != 1) return List.of();

        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();

        // Always include basic subcommands
        for (String s : SUBCOMMANDS) {
            if (s.startsWith(prefix)) out.add(s);
        }

        // Add reload only for admins (matches CraftCommand permission check)
        if (sender.hasPermission("phoenixcraft.admin") && "reload".startsWith(prefix)) {
            out.add("reload");
        }
        if (sender.hasPermission("phoenixcraft.admin") && "rl".startsWith(prefix)) {
            out.add("rl");
        }
        if (sender.hasPermission("phoenixcraft.admin") && "update".startsWith(prefix)) {
            out.add("update");
        }
        if (sender.hasPermission("phoenixcraft.admin") && "giverecipe".startsWith(prefix)) {
            out.add("giverecipe");
        }

        return out;
    }
}
