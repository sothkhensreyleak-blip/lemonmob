package com.lemonmob;

import com.lemonmob.command.CommandManager;
import com.lemonmob.config.ConfigManager;
import com.lemonmob.listener.MobListener;
import com.lemonmob.mob.MobManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class LemonMob extends JavaPlugin {

    private static LemonMob instance;
    private ConfigManager configManager;
    private MobManager mobManager;
    private CommandManager commandManager;

    @Override
    public void onEnable() {
        instance = this;
        this.configManager = new ConfigManager(this);
        this.configManager.loadAllConfigs();

        this.mobManager = new MobManager(this);
        this.mobManager.startTasks();

        getServer().getPluginManager().registerEvents(new MobListener(this), this);

        this.commandManager = new CommandManager(this);
        this.commandManager.registerCommands();

        getLogger().info("LemonMob v1.0.0 enabled successfully.");
    }

    @Override
    public void onDisable() {
        if (this.mobManager != null) {
            this.mobManager.stopTasks();
            this.mobManager.cleanupAll();
        }
        getLogger().info("LemonMob disabled.");
    }

    public static LemonMob getInstance() {
        return instance;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public MobManager getMobManager() {
        return mobManager;
    }
}
