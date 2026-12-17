package com.lemonmob.config;

import com.lemonmob.LemonMob;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Material;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

public class ConfigManager {

    private final LemonMob plugin;
    private FileConfiguration mainConfig;
    private FileConfiguration messagesConfig;
    private FileConfiguration commandsConfig;

    private final Map<String, ConfigurationSection> mobs = new LinkedHashMap<>();
    private final Map<String, File> mobFiles = new HashMap<>();
    private final Map<String, ConfigurationSection> items = new LinkedHashMap<>();
    private final Map<String, ConfigurationSection> spawns = new LinkedHashMap<>();
    private final Map<String, File> spawnFiles = new HashMap<>();

    public ConfigManager(LemonMob plugin) {
        this.plugin = plugin;
    }

    public void loadAllConfigs() {
        mobs.clear();
        mobFiles.clear();
        items.clear();
        spawns.clear();
        spawnFiles.clear();

        ensureDefaultResource("config/config.yml");
        ensureDefaultResource("messages.yml");
        ensureDefaultResource("commands.yml");

        File configFile = new File(plugin.getDataFolder(), "config/config.yml");
        this.mainConfig = YamlConfiguration.loadConfiguration(configFile);

        this.messagesConfig = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "messages.yml"));
        this.commandsConfig = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "commands.yml"));

        loadFolder("mobs", "mobs/zoobie.yml", mobs, mobFiles);
        loadFolder("items", "items/custom_paper.yml", items, null);
        loadFolder("spawns", "spawns/zoobie_spawn.yml", spawns, spawnFiles);
    }

    private void ensureDefaultResource(String resourcePath) {
        File target = new File(plugin.getDataFolder(), resourcePath);
        if (!target.exists()) {
            if (target.getParentFile() != null) {
                target.getParentFile().mkdirs();
            }
            plugin.saveResource(resourcePath, false);
        }
    }

    private void loadFolder(String folderName, String defaultResource, Map<String, ConfigurationSection> targetMap, Map<String, File> fileMap) {
        File folder = new File(plugin.getDataFolder(), folderName);
        if (!folder.exists()) {
            folder.mkdirs();
            ensureDefaultResource(defaultResource);
        }

        File[] files = folder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null) return;

        for (File file : files) {
            try {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
                for (String key : yaml.getKeys(false)) {
                    ConfigurationSection section = yaml.getConfigurationSection(key);
                    if (section != null) {
                        targetMap.put(key, section);
                        if (fileMap != null) {
                            fileMap.put(key, file);
                        }
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to load file: " + file.getName(), e);
            }
        }
    }

    public ItemStack buildItem(String itemId, int amount) {
        ConfigurationSection section = items.get(itemId);
        if (section == null) {
            Material mat = Material.matchMaterial(itemId.toUpperCase());
            return mat != null ? new ItemStack(mat, amount) : null;
        }

        String matName = section.getString("Material", "STONE");
        Material material = Material.matchMaterial(matName.toUpperCase());
        if (material == null) material = Material.STONE;

        ItemStack stack = new ItemStack(material, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            boolean smallCaps = isAutoSmallCaps();
            String display = section.getString("Display");
            if (display != null) {
                meta.displayName(SmallCapsUtil.format(display, smallCaps));
            }
            List<String> loreList = section.getStringList("Lore");
            if (!loreList.isEmpty()) {
                List<Component> loreComponents = new ArrayList<>();
                for (String line : loreList) {
                    loreComponents.add(SmallCapsUtil.format(line, smallCaps));
                }
                meta.lore(loreComponents);
            }
            for (String enchEntry : section.getStringList("Enchantments")) {
                String[] parts = enchEntry.split(":");
                Enchantment ench = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(parts[0].toLowerCase()));
                int level = parts.length > 1 ? parseInt(parts[1], 1) : 1;
                if (ench != null) {
                    meta.addEnchant(ench, level, true);
                }
            }
            if (section.getBoolean("Unbreakable", false)) {
                meta.setUnbreakable(true);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public void saveSpawnPoint(String spawnName, String mobId, String world, double x, double y, double z, double radius, int intervalSeconds, int minPerWave, int maxPerWave) {
        File file = new File(plugin.getDataFolder(), "spawns/" + spawnName.toLowerCase() + ".yml");
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set(spawnName + ".Mob", mobId);
        yaml.set(spawnName + ".World", world);
        yaml.set(spawnName + ".Coordinates.x", Math.round(x * 100.0) / 100.0);
        yaml.set(spawnName + ".Coordinates.y", Math.round(y * 100.0) / 100.0);
        yaml.set(spawnName + ".Coordinates.z", Math.round(z * 100.0) / 100.0);
        yaml.set(spawnName + ".Radius", radius);
        yaml.set(spawnName + ".IntervalSeconds", Math.max(1, intervalSeconds));
        yaml.set(spawnName + ".SpawnPerWaveMin", Math.max(1, minPerWave));
        yaml.set(spawnName + ".SpawnPerWaveMax", Math.max(Math.max(1, minPerWave), maxPerWave));
        yaml.set(spawnName + ".MaxMobs", 50);
        try {
            yaml.save(file);
            loadAllConfigs();
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save spawn file", e);
        }
    }

    public boolean updateSpawnProperty(String spawnName, String path, Object value) {
        File file = spawnFiles.get(spawnName);
        if (file == null || !file.exists()) return false;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set(spawnName + "." + path, value);
        try {
            yaml.save(file);
            loadAllConfigs();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public boolean deleteSpawnPoint(String spawnName) {
        File folder = new File(plugin.getDataFolder(), "spawns");
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null) return false;
        boolean deleted = false;
        for (File file : files) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            if (yaml.contains(spawnName)) {
                yaml.set(spawnName, null);
                try {
                    if (yaml.getKeys(false).isEmpty()) {
                        file.delete();
                    } else {
                        yaml.save(file);
                    }
                    deleted = true;
                } catch (IOException e) {
                    plugin.getLogger().log(Level.SEVERE, "Failed updating spawn file", e);
                }
            }
        }
        if (deleted) loadAllConfigs();
        return deleted;
    }

    public boolean updateMobProperty(String mobId, String path, Object value) {
        File file = mobFiles.get(mobId);
        if (file == null || !file.exists()) return false;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set(mobId + "." + path, value);
        try {
            yaml.save(file);
            loadAllConfigs();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public Component getMessage(String key, Map<String, String> placeholders) {
        String prefix = messagesConfig.getString("prefix", "&e[&6LemonMob&e] ");
        String raw = messagesConfig.getString("messages." + key, "&cMissing message: " + key);
        raw = raw.replace("%prefix%", prefix);
        if (placeholders != null) {
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                raw = raw.replace("%" + entry.getKey() + "%", entry.getValue());
            }
        }
        return SmallCapsUtil.format(raw, false);
    }

    public String getUsage(String key) {
        return commandsConfig.getString("usage." + key, "/mob");
    }

    public boolean isAutoSmallCaps() {
        return mainConfig.getBoolean("settings.auto-small-caps", true);
    }

    public int getMaxMobsPerWorld() {
        return mainConfig.getInt("settings.max-mobs-per-world", 250);
    }

    public int getCleanupIntervalSeconds() {
        return mainConfig.getInt("settings.cleanup-interval-seconds", 300);
    }

    public int getSpawnerTickSeconds() {
        return mainConfig.getInt("settings.spawner-tick-seconds", 1);
    }

    public Map<String, ConfigurationSection> getMobs() {
        return mobs;
    }

    public Map<String, ConfigurationSection> getItems() {
        return items;
    }

    public Map<String, ConfigurationSection> getSpawns() {
        return spawns;
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
