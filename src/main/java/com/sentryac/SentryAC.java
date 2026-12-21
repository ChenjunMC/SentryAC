package com.sentryac;

import com.sentryac.command.SentryCommand;
import com.sentryac.gui.GuiManager;
import com.sentryac.listener.BlockListener;
import com.sentryac.listener.CombatListener;
import com.sentryac.listener.MiscListener;
import com.sentryac.listener.MovementListener;
import com.sentryac.listener.PlayerListener;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SentryAC extends JavaPlugin {

    private static SentryAC instance;

    private Settings settings;
    private AdaptationManager adaptationManager;
    private ExemptionManager exemptionManager;
    private ViolationManager violationManager;
    private GuiManager guiManager;
    private final Map<UUID, PlayerProfile> profiles = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        this.settings = new Settings(getConfig());
        this.adaptationManager = new AdaptationManager(this);
        this.exemptionManager = new ExemptionManager(this);
        this.violationManager = new ViolationManager(this);
        this.guiManager = new GuiManager(this);

        Bukkit.getPluginManager().registerEvents(guiManager, this);
        Bukkit.getPluginManager().registerEvents(new PlayerListener(this), this);
        Bukkit.getPluginManager().registerEvents(new MovementListener(this), this);
        Bukkit.getPluginManager().registerEvents(new CombatListener(this), this);
        Bukkit.getPluginManager().registerEvents(new BlockListener(this), this);
        Bukkit.getPluginManager().registerEvents(new MiscListener(this), this);

        SentryCommand command = new SentryCommand(this);
        if (getCommand("sentryac") != null) {
            getCommand("sentryac").setExecutor(command);
            getCommand("sentryac").setTabCompleter(command);
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            profile(p);
        }

        long active = adaptationManager.entries().stream()
                .filter(e -> !e.key.equals("OtherPlugins") && e.installed && e.enabled).count();
        getLogger().info("已启用 | 适配项 " + active + " 个 | 服务端 " + Bukkit.getVersion());
    }

    @Override
    public void onDisable() {
        profiles.clear();
    }

    /** 配置被修改（GUI/命令）后调用：保存并刷新内存中的配置快照与适配，不清空玩家数据 */
    public void applyConfigChange() {
        saveConfig();
        this.settings = new Settings(getConfig());
        this.adaptationManager.refresh();
    }

    public void reloadAll() {
        reloadConfig();
        this.settings = new Settings(getConfig());
        this.adaptationManager.refresh();
        profiles.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerProfile prof = profile(p);
            exemptionManager.grace(prof, 2000L);
        }
    }

    public static SentryAC get() {
        return instance;
    }

    public Settings settings() {
        return settings;
    }

    public AdaptationManager adaptations() {
        return adaptationManager;
    }

    public ExemptionManager exemption() {
        return exemptionManager;
    }

    public ViolationManager violations() {
        return violationManager;
    }

    public GuiManager gui() {
        return guiManager;
    }

    public Map<UUID, PlayerProfile> profiles() {
        return profiles;
    }

    public PlayerProfile profile(Player p) {
        PlayerProfile prof = profiles.get(p.getUniqueId());
        if (prof == null) {
            prof = new PlayerProfile(p.getUniqueId(), p.getName());
            profiles.put(p.getUniqueId(), prof);
        }
        return prof;
    }

    public PlayerProfile profileOrNull(UUID uuid) {
        return profiles.get(uuid);
    }
}
