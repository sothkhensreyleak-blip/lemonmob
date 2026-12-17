package com.lemonmob.command;

import com.lemonmob.LemonMob;
import com.lemonmob.config.ConfigManager;
import com.lemonmob.mob.MobManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class CommandManager implements CommandExecutor, TabCompleter {

    private final LemonMob plugin;

    public CommandManager(LemonMob plugin) {
        this.plugin = plugin;
    }

    public void registerCommands() {
        var cmd = plugin.getCommand("mob");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        ConfigManager cfg = plugin.getConfigManager();
        MobManager mobManager = plugin.getMobManager();

        if (!sender.hasPermission("lemonmob.admin")) {
            sender.sendMessage(cfg.getMessage("no-permission", null));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender, cfg);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "spawn" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(cfg.getMessage("player-only", null));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(cfg.getMessage("usage", Map.of("usage", cfg.getUsage("spawn"))));
                    return true;
                }
                String mobId = args[1];
                if (!cfg.getMobs().containsKey(mobId)) {
                    sender.sendMessage(cfg.getMessage("invalid-mob", Map.of("mob", mobId)));
                    return true;
                }
                int amount = args.length >= 3 ? parseInt(args[2], mobManager.getRandomMobAmount(mobId)) : mobManager.getRandomMobAmount(mobId);
                for (int i = 0; i < amount; i++) {
                    mobManager.spawnMob(mobId, player.getLocation());
                }
                sender.sendMessage(cfg.getMessage("spawn-success", Map.of("mob", mobId, "amount", String.valueOf(amount))));
            }
            case "spawnat" -> {
                if (args.length < 6) {
                    sender.sendMessage(cfg.getMessage("usage", Map.of("usage", cfg.getUsage("spawnat"))));
                    return true;
                }
                String mobId = args[1];
                if (!cfg.getMobs().containsKey(mobId)) {
                    sender.sendMessage(cfg.getMessage("invalid-mob", Map.of("mob", mobId)));
                    return true;
                }
                World world = Bukkit.getWorld(args[2]);
                if (world == null) {
                    sender.sendMessage(cfg.getMessage("invalid-world", Map.of("world", args[2])));
                    return true;
                }
                double x = parseDouble(args[3], 0);
                double y = parseDouble(args[4], 64);
                double z = parseDouble(args[5], 0);
                int amount = args.length >= 7 ? parseInt(args[6], mobManager.getRandomMobAmount(mobId)) : mobManager.getRandomMobAmount(mobId);
                Location loc = new Location(world, x, y, z);
                for (int i = 0; i < amount; i++) {
                    mobManager.spawnMob(mobId, loc);
                }
                sender.sendMessage(cfg.getMessage("spawn-success", Map.of("mob", mobId, "amount", String.valueOf(amount))));
            }
            case "setspawn" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(cfg.getMessage("player-only", null));
                    return true;
                }
                if (args.length < 3) {
                    sender.sendMessage(cfg.getMessage("usage", Map.of("usage", cfg.getUsage("setspawn"))));
                    return true;
                }
                String spawnName = args[1];
                String mobId = args[2];
                if (!cfg.getMobs().containsKey(mobId)) {
                    sender.sendMessage(cfg.getMessage("invalid-mob", Map.of("mob", mobId)));
                    return true;
                }
                double radius = args.length >= 4 ? parseDouble(args[3], 3.0) : 3.0;
                int interval = args.length >= 5 ? parseTimeToSeconds(args[4], 10) : 10;
                int minWave = args.length >= 6 ? parseInt(args[5], 2) : 2;
                int maxWave = args.length >= 7 ? parseInt(args[6], 5) : 5;
                Location loc = player.getLocation();
                cfg.saveSpawnPoint(spawnName, mobId, loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(), radius, interval, minWave, maxWave);
                sender.sendMessage(cfg.getMessage("setspawn-success", Map.of(
                        "spawn", spawnName,
                        "mob", mobId,
                        "radius", String.valueOf(radius),
                        "interval", String.valueOf(interval),
                        "min", String.valueOf(minWave),
                        "max", String.valueOf(maxWave)
                )));
            }
            case "setinterval" -> {
                if (args.length < 3) {
                    sender.sendMessage(cfg.getMessage("usage", Map.of("usage", cfg.getUsage("setinterval"))));
                    return true;
                }
                String spawnName = args[1];
                int seconds = parseTimeToSeconds(args[2], 10);
                if (!cfg.updateSpawnProperty(spawnName, "IntervalSeconds", seconds)) {
                    sender.sendMessage(cfg.getMessage("delspawn-not-found", Map.of("spawn", spawnName)));
                    return true;
                }
                sender.sendMessage(cfg.getMessage("setinterval-success", Map.of("spawn", spawnName, "seconds", String.valueOf(seconds))));
            }
            case "setbatch" -> {
                if (args.length < 4) {
                    sender.sendMessage(cfg.getMessage("usage", Map.of("usage", cfg.getUsage("setbatch"))));
                    return true;
                }
                String spawnName = args[1];
                int min = Math.max(1, parseInt(args[2], 1));
                int max = Math.max(min, parseInt(args[3], min));
                if (!cfg.updateSpawnProperty(spawnName, "SpawnPerWaveMin", min) || !cfg.updateSpawnProperty(spawnName, "SpawnPerWaveMax", max)) {
                    sender.sendMessage(cfg.getMessage("delspawn-not-found", Map.of("spawn", spawnName)));
                    return true;
                }
                sender.sendMessage(cfg.getMessage("setbatch-success", Map.of("spawn", spawnName, "min", String.valueOf(min), "max", String.valueOf(max))));
            }
            case "delspawn" -> {
                if (args.length < 2) {
                    sender.sendMessage(cfg.getMessage("usage", Map.of("usage", cfg.getUsage("delspawn"))));
                    return true;
                }
                String spawnName = args[1];
                if (cfg.deleteSpawnPoint(spawnName)) {
                    sender.sendMessage(cfg.getMessage("delspawn-success", Map.of("spawn", spawnName)));
                } else {
                    sender.sendMessage(cfg.getMessage("delspawn-not-found", Map.of("spawn", spawnName)));
                }
            }
            case "spawnlist" -> {
                sender.sendMessage("§6Active Spawns: §e" + String.join(", ", cfg.getSpawns().keySet()));
            }
            case "setrange" -> {
                if (args.length < 4) {
                    sender.sendMessage(cfg.getMessage("usage", Map.of("usage", cfg.getUsage("setrange"))));
                    return true;
                }
                String mobId = args[1];
                String type = args[2].toLowerCase();
                double val = parseDouble(args[3], 16.0);
                String path = switch (type) {
                    case "view" -> "ViewRange";
                    case "chase" -> "ChaseRange";
                    case "attack" -> "AttackRange";
                    default -> null;
                };
                if (path == null || !cfg.updateMobProperty(mobId, path, val)) {
                    sender.sendMessage(cfg.getMessage("invalid-mob", Map.of("mob", mobId)));
                    return true;
                }
                sender.sendMessage(cfg.getMessage("setrange-success", Map.of("mob", mobId, "type", type, "value", String.valueOf(val))));
            }
            case "setamount" -> {
                if (args.length < 4) {
                    sender.sendMessage(cfg.getMessage("usage", Map.of("usage", cfg.getUsage("setamount"))));
                    return true;
                }
                String mobId = args[1];
                int min = Math.max(1, parseInt(args[2], 1));
                int max = Math.max(min, parseInt(args[3], min));
                if (!cfg.updateMobProperty(mobId, "MinAmount", min) || !cfg.updateMobProperty(mobId, "MaxAmount", max)) {
                    sender.sendMessage(cfg.getMessage("invalid-mob", Map.of("mob", mobId)));
                    return true;
                }
                sender.sendMessage(cfg.getMessage("setamount-success", Map.of("mob", mobId, "min", String.valueOf(min), "max", String.valueOf(max))));
            }
            case "item" -> {
                if (args.length < 2) {
                    sender.sendMessage(cfg.getMessage("usage", Map.of("usage", cfg.getUsage("item"))));
                    return true;
                }
                String itemId = args[1];
                int amount = args.length >= 3 ? parseInt(args[2], 1) : 1;
                Player target = args.length >= 4 ? Bukkit.getPlayer(args[3]) : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(cfg.getMessage("player-only", null));
                    return true;
                }
                ItemStack stack = cfg.buildItem(itemId, amount);
                if (stack == null) {
                    sender.sendMessage(cfg.getMessage("invalid-item", Map.of("item", itemId)));
                    return true;
                }
                target.getInventory().addItem(stack);
                sender.sendMessage(cfg.getMessage("item-given", Map.of("item", itemId, "amount", String.valueOf(amount), "player", target.getName())));
            }
            case "list" -> {
                sender.sendMessage("§6Loaded Mobs: §e" + String.join(", ", cfg.getMobs().keySet()));
            }
            case "info" -> {
                if (args.length < 2) {
                    sender.sendMessage(cfg.getMessage("usage", Map.of("usage", cfg.getUsage("info"))));
                    return true;
                }
                ConfigurationSection sec = cfg.getMobs().get(args[1]);
                if (sec == null) {
                    sender.sendMessage(cfg.getMessage("invalid-mob", Map.of("mob", args[1])));
                    return true;
                }
                sender.sendMessage("§6Mob: §e" + args[1] + " §7| §fType: §e" + sec.getString("Type")
                        + " §7| §fHP: §c" + sec.getDouble("Health") + " §7| §fDMG: §c" + sec.getDouble("Damage"));
            }
            case "killall" -> {
                String filter = args.length >= 2 ? args[1] : "all";
                int removed = mobManager.killAll(filter);
                sender.sendMessage(cfg.getMessage("killall-success", Map.of("count", String.valueOf(removed))));
            }
            case "reload" -> {
                cfg.loadAllConfigs();
                mobManager.startTasks();
                sender.sendMessage(cfg.getMessage("reload-complete", null));
            }
            default -> sendHelp(sender, cfg);
        }
        return true;
    }

    private void sendHelp(CommandSender sender, ConfigManager cfg) {
        sender.sendMessage("§6=== LemonMob Commands ===");
        for (String key : List.of("spawn", "spawnat", "setspawn", "delspawn", "spawnlist", "setinterval", "setbatch", "setrange", "setamount", "item", "list", "info", "killall", "reload")) {
            sender.sendMessage("§e" + cfg.getUsage(key));
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        ConfigManager cfg = plugin.getConfigManager();
        if (args.length == 1) {
            return filter(List.of("spawn", "spawnat", "setspawn", "delspawn", "spawnlist", "setinterval", "setbatch", "setrange", "setamount", "item", "list", "info", "killall", "reload"), args[0]);
        }
        if (args.length == 2) {
            return switch (args[0].toLowerCase()) {
                case "spawn", "spawnat", "setrange", "setamount", "info" -> filter(new ArrayList<>(cfg.getMobs().keySet()), args[1]);
                case "delspawn", "setinterval", "setbatch" -> filter(new ArrayList<>(cfg.getSpawns().keySet()), args[1]);
                case "item" -> filter(new ArrayList<>(cfg.getItems().keySet()), args[1]);
                case "killall" -> {
                    List<String> opts = new ArrayList<>(cfg.getMobs().keySet());
                    opts.add("all");
                    yield filter(opts, args[1]);
                }
                default -> Collections.emptyList();
            };
        }
        if (args.length == 3) {
            return switch (args[0].toLowerCase()) {
                case "setspawn" -> filter(new ArrayList<>(cfg.getMobs().keySet()), args[2]);
                case "setrange" -> filter(List.of("view", "chase", "attack"), args[2]);
                case "spawnat" -> filter(Bukkit.getWorlds().stream().map(World::getName).toList(), args[2]);
                default -> Collections.emptyList();
            };
        }
        return Collections.emptyList();
    }

    private List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase();
        return options.stream().filter(s -> s.toLowerCase().startsWith(lower)).toList();
    }

    private int parseTimeToSeconds(String input, int defSeconds) {
        if (input == null || input.isBlank()) return defSeconds;
        String trimmed = input.trim().toLowerCase();
        try {
            if (trimmed.endsWith("m")) {
                int mins = Integer.parseInt(trimmed.substring(0, trimmed.length() - 1));
                return Math.max(1, mins * 60);
            }
            if (trimmed.endsWith("s")) {
                int secs = Integer.parseInt(trimmed.substring(0, trimmed.length() - 1));
                return Math.max(1, secs);
            }
            return Math.max(1, Integer.parseInt(trimmed));
        } catch (NumberFormatException e) {
            return defSeconds;
        }
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private double parseDouble(String s, double def) {
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
