package com.lemonmob.mob;

import com.lemonmob.LemonMob;
import com.lemonmob.config.ConfigManager;
import com.lemonmob.config.SmallCapsUtil;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class MobManager {

    private final LemonMob plugin;
    private final NamespacedKey mobIdKey;
    private final NamespacedKey spawnIdKey;

    private final Map<UUID, String> activeMobs = new ConcurrentHashMap<>();
    private final Map<String, Long> skillCooldowns = new ConcurrentHashMap<>();
    private final Map<String, Long> nextSpawnTimeMillis = new ConcurrentHashMap<>();
    private final Map<String, Set<UUID>> spawnPointEntities = new ConcurrentHashMap<>();

    private BukkitTask sharedTickTask;
    private BukkitTask spawnerTask;
    private int tickCounter = 0;

    public MobManager(LemonMob plugin) {
        this.plugin = plugin;
        this.mobIdKey = new NamespacedKey(plugin, "lemon_mob_id");
        this.spawnIdKey = new NamespacedKey(plugin, "lemon_spawn_id");
    }

    public void startTasks() {
        stopTasks();

        this.sharedTickTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            tickCounter++;
            Iterator<Map.Entry<UUID, String>> it = activeMobs.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, String> entry = it.next();
                Entity entity = Bukkit.getEntity(entry.getKey());
                if (entity == null || !entity.isValid() || entity.isDead()) {
                    it.remove();
                    continue;
                }
                if (entity instanceof LivingEntity living) {
                    handleTimerSkills(living, entry.getValue(), tickCounter);
                }
            }

            int cleanupInterval = plugin.getConfigManager().getCleanupIntervalSeconds();
            if (cleanupInterval > 0 && tickCounter % cleanupInterval == 0) {
                cleanupOrphaned();
            }
        }, 20L, 20L);

        int spawnerSeconds = Math.max(1, plugin.getConfigManager().getSpawnerTickSeconds());
        this.spawnerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::processSpawners, 20L, spawnerSeconds * 20L);
    }

    public void stopTasks() {
        if (sharedTickTask != null) {
            sharedTickTask.cancel();
            sharedTickTask = null;
        }
        if (spawnerTask != null) {
            spawnerTask.cancel();
            spawnerTask = null;
        }
    }

    public int getRandomMobAmount(String mobId) {
        ConfigurationSection section = plugin.getConfigManager().getMobs().get(mobId);
        if (section == null) return 1;
        int min = Math.max(1, section.getInt("MinAmount", 1));
        int max = Math.max(min, section.getInt("MaxAmount", min));
        if (min == max) return min;
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    public int getRandomWaveAmount(ConfigurationSection spawnSec, String mobId) {
        if (spawnSec != null && (spawnSec.contains("SpawnPerWaveMin") || spawnSec.contains("SpawnPerWaveMax"))) {
            int min = Math.max(1, spawnSec.getInt("SpawnPerWaveMin", 1));
            int max = Math.max(min, spawnSec.getInt("SpawnPerWaveMax", min));
            if (min == max) return min;
            return ThreadLocalRandom.current().nextInt(min, max + 1);
        }
        return getRandomMobAmount(mobId);
    }

    public LivingEntity spawnMob(String mobId, Location location) {
        return spawnMob(mobId, location, null);
    }

    public LivingEntity spawnMob(String mobId, Location location, String spawnPointId) {
        ConfigManager cfg = plugin.getConfigManager();
        ConfigurationSection section = cfg.getMobs().get(mobId);
        if (section == null || location == null || location.getWorld() == null) {
            return null;
        }

        long worldCount = activeMobs.keySet().stream()
                .map(Bukkit::getEntity)
                .filter(e -> e != null && e.getWorld().equals(location.getWorld()))
                .count();
        if (worldCount >= cfg.getMaxMobsPerWorld()) {
            return null;
        }

        EntityType type;
        try {
            type = EntityType.valueOf(section.getString("Type", "ZOMBIE").toUpperCase());
        } catch (IllegalArgumentException e) {
            type = EntityType.ZOMBIE;
        }

        Entity spawned = location.getWorld().spawnEntity(location, type);
        if (!(spawned instanceof LivingEntity entity)) {
            spawned.remove();
            return null;
        }

        entity.getPersistentDataContainer().set(mobIdKey, PersistentDataType.STRING, mobId);
        if (spawnPointId != null) {
            entity.getPersistentDataContainer().set(spawnIdKey, PersistentDataType.STRING, spawnPointId);
        }
        entity.setRemoveWhenFarAway(false);

        String display = section.getString("Display");
        if (display != null && !display.isEmpty()) {
            entity.customName(SmallCapsUtil.format(display, cfg.isAutoSmallCaps()));
            entity.setCustomNameVisible(true);
        }

        setAttribute(entity, Attribute.MAX_HEALTH, section.getDouble("Health", 20.0));
        entity.setHealth(section.getDouble("Health", 20.0));
        setAttribute(entity, Attribute.ATTACK_DAMAGE, section.getDouble("Damage", 5.0));
        setAttribute(entity, Attribute.MOVEMENT_SPEED, section.getDouble("MovementSpeed", 0.25));
        setAttribute(entity, Attribute.KNOCKBACK_RESISTANCE, section.getDouble("KnockbackResistance", 0.0));
        setAttribute(entity, Attribute.FOLLOW_RANGE, section.getDouble("ViewRange", 32.0));

        ConfigurationSection equip = section.getConfigurationSection("Equipment");
        EntityEquipment eq = entity.getEquipment();
        if (equip != null && eq != null) {
            applyEquip(eq, equip.getString("MainHand"), cfg, "MAIN");
            applyEquip(eq, equip.getString("OffHand"), cfg, "OFF");
            applyEquip(eq, equip.getString("Helmet"), cfg, "HELMET");
            applyEquip(eq, equip.getString("Chestplate"), cfg, "CHEST");
            applyEquip(eq, equip.getString("Leggings"), cfg, "LEGS");
            applyEquip(eq, equip.getString("Boots"), cfg, "BOOTS");
        }

        for (String effectStr : section.getStringList("Effects")) {
            PotionEffect effect = parseEffect(effectStr);
            if (effect != null) {
                entity.addPotionEffect(effect);
            }
        }

        activeMobs.put(entity.getUniqueId(), mobId);
        triggerSkills(entity, mobId, "onSpawn", null);
        return entity;
    }

    private void applyEquip(EntityEquipment eq, String itemId, ConfigManager cfg, String slot) {
        if (itemId == null || itemId.isEmpty()) return;
        ItemStack stack = cfg.buildItem(itemId, 1);
        if (stack == null) return;
        switch (slot) {
            case "MAIN" -> { eq.setItemInMainHand(stack); eq.setItemInMainHandDropChance(0f); }
            case "OFF" -> { eq.setItemInOffHand(stack); eq.setItemInOffHandDropChance(0f); }
            case "HELMET" -> { eq.setHelmet(stack); eq.setHelmetDropChance(0f); }
            case "CHEST" -> { eq.setChestplate(stack); eq.setChestplateDropChance(0f); }
            case "LEGS" -> { eq.setLeggings(stack); eq.setLeggingsDropChance(0f); }
            case "BOOTS" -> { eq.setBoots(stack); eq.setBootsDropChance(0f); }
        }
    }

    private void setAttribute(LivingEntity entity, Attribute attribute, double value) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    public PotionEffect parseEffect(String raw) {
        String[] parts = raw.split(":");
        NamespacedKey key = NamespacedKey.minecraft(parts[0].trim().toLowerCase());
        PotionEffectType type = Registry.EFFECT.get(key);
        if (type == null) {
            type = PotionEffectType.getByName(parts[0].trim().toUpperCase());
        }
        if (type == null) return null;

        int level = parts.length > 1 ? Math.max(0, parseInt(parts[1], 1) - 1) : 0;
        int durationSeconds = parts.length > 2 ? parseInt(parts[2], -1) : -1;
        int ticks = durationSeconds < 0 ? PotionEffect.INFINITE_DURATION : durationSeconds * 20;
        return new PotionEffect(type, ticks, level, false, true);
    }

    public void triggerSkills(LivingEntity caster, String mobId, String triggerType, LivingEntity target) {
        ConfigurationSection section = plugin.getConfigManager().getMobs().get(mobId);
        if (section == null) return;

        List<Map<?, ?>> skills = section.getMapList("Skills");
        if (skills.isEmpty()) return;

        for (int i = 0; i < skills.size(); i++) {
            Map<?, ?> skillMap = skills.get(i);
            Object trigObj = skillMap.get("trigger");
            if (trigObj == null || !trigObj.toString().equalsIgnoreCase(triggerType)) continue;

            double chance = skillMap.containsKey("chance") ? Double.parseDouble(skillMap.get("chance").toString()) : 1.0;
            if (ThreadLocalRandom.current().nextDouble() > chance) continue;

            int cooldown = skillMap.containsKey("cooldown") ? Integer.parseInt(skillMap.get("cooldown").toString()) : 0;
            if (cooldown > 0) {
                String cdKey = caster.getUniqueId() + ":" + i;
                long now = System.currentTimeMillis();
                long readyAt = skillCooldowns.getOrDefault(cdKey, 0L);
                if (now < readyAt) continue;
                skillCooldowns.put(cdKey, now + (cooldown * 1000L));
            }

            Object skillObj = skillMap.get("skill");
            if (skillObj != null) {
                executeSkill(caster, skillObj.toString(), target);
            }
        }
    }

    private void handleTimerSkills(LivingEntity caster, String mobId, int secondsElapsed) {
        ConfigurationSection section = plugin.getConfigManager().getMobs().get(mobId);
        if (section == null) return;

        List<Map<?, ?>> skills = section.getMapList("Skills");
        if (skills.isEmpty()) return;

        for (Map<?, ?> skillMap : skills) {
            Object trigObj = skillMap.get("trigger");
            if (trigObj == null) continue;
            String trig = trigObj.toString();
            if (trig.toLowerCase().startsWith("ontimer:")) {
                int interval = parseInt(trig.split(":")[1], 10);
                if (interval > 0 && secondsElapsed % interval == 0) {
                    double chance = skillMap.containsKey("chance") ? Double.parseDouble(skillMap.get("chance").toString()) : 1.0;
                    if (ThreadLocalRandom.current().nextDouble() <= chance && skillMap.get("skill") != null) {
                        LivingEntity target = (caster instanceof Mob mob) ? mob.getTarget() : null;
                        executeSkill(caster, skillMap.get("skill").toString(), target);
                    }
                }
            }
        }
    }

    public void executeSkill(LivingEntity caster, String skillLine, LivingEntity target) {
        String name = skillLine.contains("{") ? skillLine.substring(0, skillLine.indexOf('{')).trim().toUpperCase() : skillLine.trim().toUpperCase();
        Map<String, String> params = parseParams(skillLine);

        switch (name) {
            case "POTION" -> {
                String typeStr = params.getOrDefault("type", "POISON");
                int duration = parseInt(params.getOrDefault("duration", "100"), 100);
                int level = Math.max(0, parseInt(params.getOrDefault("level", "1"), 1) - 1);
                PotionEffectType type = Registry.EFFECT.get(NamespacedKey.minecraft(typeStr.toLowerCase()));
                if (type == null) type = PotionEffectType.getByName(typeStr.toUpperCase());
                LivingEntity recipient = "self".equalsIgnoreCase(params.get("target")) ? caster : (target != null ? target : caster);
                if (type != null) {
                    recipient.addPotionEffect(new PotionEffect(type, duration, level));
                }
            }
            case "KNOCKBACK" -> {
                double power = Double.parseDouble(params.getOrDefault("power", "1.2"));
                if (target != null) {
                    Vector dir = target.getLocation().toVector().subtract(caster.getLocation().toVector()).normalize();
                    dir.setY(0.4);
                    target.setVelocity(dir.multiply(power));
                }
            }
            case "HEAL" -> {
                double amount = Double.parseDouble(params.getOrDefault("amount", "10.0"));
                AttributeInstance maxHp = caster.getAttribute(Attribute.MAX_HEALTH);
                double max = maxHp != null ? maxHp.getValue() : 20.0;
                caster.setHealth(Math.min(max, caster.getHealth() + amount));
            }
            case "DAMAGE" -> {
                double amount = Double.parseDouble(params.getOrDefault("amount", "5.0"));
                if (target != null) {
                    target.damage(amount, caster);
                }
            }
            case "LIGHTNING" -> {
                if (target != null) {
                    target.getWorld().strikeLightning(target.getLocation());
                }
            }
            case "SOUND" -> {
                String soundName = params.getOrDefault("type", "ENTITY_ENDER_DRAGON_GROWL").toUpperCase();
                try {
                    Sound sound = Sound.valueOf(soundName);
                    caster.getWorld().playSound(caster.getLocation(), sound, 1.0f, 1.0f);
                } catch (IllegalArgumentException ignored) {}
            }
            case "PARTICLE" -> {
                String particleName = params.getOrDefault("type", "FLAME").toUpperCase();
                int count = parseInt(params.getOrDefault("count", "20"), 20);
                try {
                    Particle particle = Particle.valueOf(particleName);
                    caster.getWorld().spawnParticle(particle, caster.getLocation().add(0, 1, 0), count, 0.5, 0.5, 0.5, 0.05);
                } catch (IllegalArgumentException ignored) {}
            }
            case "LEAP" -> {
                double power = Double.parseDouble(params.getOrDefault("power", "1.2"));
                if (target != null) {
                    Vector dir = target.getLocation().toVector().subtract(caster.getLocation().toVector()).normalize();
                    dir.setY(0.5);
                    caster.setVelocity(dir.multiply(power));
                }
            }
            default -> {
                PotionEffect direct = parseEffect(name + ":1:5");
                if (direct != null) {
                    LivingEntity recipient = target != null ? target : caster;
                    recipient.addPotionEffect(direct);
                }
            }
        }
    }

    private Map<String, String> parseParams(String skillLine) {
        Map<String, String> map = new HashMap<>();
        int start = skillLine.indexOf('{');
        int end = skillLine.lastIndexOf('}');
        if (start != -1 && end > start) {
            String body = skillLine.substring(start + 1, end);
            for (String pair : body.split(";")) {
                String[] kv = pair.split("=", 2);
                if (kv.length == 2) {
                    map.put(kv[0].trim().toLowerCase(), kv[1].trim());
                }
            }
        }
        return map;
    }

    private void processSpawners() {
        ConfigManager cfg = plugin.getConfigManager();
        long now = System.currentTimeMillis();

        for (Map.Entry<String, ConfigurationSection> entry : cfg.getSpawns().entrySet()) {
            String spawnName = entry.getKey();
            ConfigurationSection sec = entry.getValue();
            String mobId = sec.getString("Mob");
            String worldName = sec.getString("World", "world");
            World world = Bukkit.getWorld(worldName);
            if (mobId == null || world == null) continue;

            double x = sec.getDouble("Coordinates.x");
            double y = sec.getDouble("Coordinates.y");
            double z = sec.getDouble("Coordinates.z");
            double radius = sec.getDouble("Radius", 3.0);
            int maxMobs = sec.getInt("MaxMobs", 50);

            int intervalSeconds;
            if (sec.contains("IntervalSeconds")) {
                intervalSeconds = Math.max(1, sec.getInt("IntervalSeconds", 10));
            } else if (sec.contains("IntervalMinutes")) {
                intervalSeconds = Math.max(1, sec.getInt("IntervalMinutes", 1) * 60);
            } else {
                intervalSeconds = Math.max(1, sec.getInt("Cooldown", 10));
            }

            Location center = new Location(world, x, y, z);
            if (!center.getChunk().isLoaded()) continue;

            Set<UUID> tracked = spawnPointEntities.computeIfAbsent(spawnName, k -> ConcurrentHashMap.newKeySet());
            tracked.removeIf(uuid -> {
                Entity e = Bukkit.getEntity(uuid);
                return e == null || !e.isValid() || e.isDead();
            });

            if (tracked.size() >= maxMobs) continue;

            long nextRun = nextSpawnTimeMillis.getOrDefault(spawnName, 0L);
            if (now < nextRun) continue;

            nextSpawnTimeMillis.put(spawnName, now + (intervalSeconds * 1000L));

            int waveCount = getRandomWaveAmount(sec, mobId);
            int allowedToSpawn = Math.min(waveCount, maxMobs - tracked.size());

            for (int i = 0; i < allowedToSpawn; i++) {
                double offsetX = (ThreadLocalRandom.current().nextDouble() * 2 - 1) * radius;
                double offsetZ = (ThreadLocalRandom.current().nextDouble() * 2 - 1) * radius;
                Location spawnLoc = center.clone().add(offsetX, 0, offsetZ);

                LivingEntity spawned = spawnMob(mobId, spawnLoc, spawnName);
                if (spawned != null) {
                    tracked.add(spawned.getUniqueId());
                }
            }
        }
    }

    public String getMobId(Entity entity) {
        if (entity == null) return null;
        return entity.getPersistentDataContainer().get(mobIdKey, PersistentDataType.STRING);
    }

    public void unregisterMob(UUID uuid) {
        activeMobs.remove(uuid);
        skillCooldowns.keySet().removeIf(k -> k.startsWith(uuid.toString()));
    }

    public int killAll(String filterMobId) {
        int count = 0;
        Iterator<Map.Entry<UUID, String>> it = activeMobs.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, String> entry = it.next();
            if (filterMobId == null || filterMobId.equalsIgnoreCase("all") || filterMobId.equalsIgnoreCase(entry.getValue())) {
                Entity e = Bukkit.getEntity(entry.getKey());
                if (e != null) e.remove();
                it.remove();
                count++;
            }
        }
        return count;
    }

    public void cleanupAll() {
        killAll("all");
    }

    private void cleanupOrphaned() {
        activeMobs.entrySet().removeIf(entry -> {
            Entity e = Bukkit.getEntity(entry.getKey());
            return e == null || !e.isValid() || e.isDead();
        });
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
