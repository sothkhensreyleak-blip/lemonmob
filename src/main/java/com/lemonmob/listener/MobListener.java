package com.lemonmob.listener;

import com.lemonmob.LemonMob;
import com.lemonmob.config.ConfigManager;
import com.lemonmob.mob.MobManager;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class MobListener implements Listener {

    private final LemonMob plugin;

    public MobListener(LemonMob plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        MobManager mobManager = plugin.getMobManager();

        LivingEntity damagerLiving = null;
        if (event.getDamager() instanceof LivingEntity living) {
            damagerLiving = living;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof LivingEntity shooter) {
            damagerLiving = shooter;
        }

        if (damagerLiving != null) {
            String attackerMobId = mobManager.getMobId(damagerLiving);
            if (attackerMobId != null && event.getEntity() instanceof LivingEntity victim) {
                mobManager.triggerSkills(damagerLiving, attackerMobId, "onAttack", victim);
            }
        }

        if (event.getEntity() instanceof LivingEntity defender) {
            String defenderMobId = mobManager.getMobId(defender);
            if (defenderMobId != null) {
                mobManager.triggerSkills(defender, defenderMobId, "onDamaged", damagerLiving);
            }
        }
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        MobManager mobManager = plugin.getMobManager();
        String mobId = mobManager.getMobId(entity);
        if (mobId == null) return;

        LivingEntity killer = entity.getKiller();
        mobManager.triggerSkills(entity, mobId, "onDeath", killer);

        ConfigManager cfg = plugin.getConfigManager();
        ConfigurationSection section = cfg.getMobs().get(mobId);
        if (section != null) {
            event.getDrops().clear();
            List<Map<?, ?>> drops = section.getMapList("Drops");
            for (Map<?, ?> dropMap : drops) {
                Object itemObj = dropMap.get("item");
                if (itemObj == null) continue;
                double chance = dropMap.containsKey("chance") ? Double.parseDouble(dropMap.get("chance").toString()) : 1.0;
                if (ThreadLocalRandom.current().nextDouble() <= chance) {
                    int amount = dropMap.containsKey("amount") ? Integer.parseInt(dropMap.get("amount").toString()) : 1;
                    ItemStack stack = cfg.buildItem(itemObj.toString(), amount);
                    if (stack != null) {
                        event.getDrops().add(stack);
                    }
                }
            }
        }

        mobManager.unregisterMob(entity.getUniqueId());
    }
}
