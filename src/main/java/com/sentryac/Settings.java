package com.sentryac;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 配置快照：启动/重载时解析一次，检测热路径直接读字段，避免反复查询 Config。
 */
public final class Settings {

    public final String prefix;
    public final boolean alertToConsole;
    public final long alertCooldownMs;
    public final boolean logFile;
    public final int vlDecaySeconds;
    public final List<String> punishCommands;
    public final long punishCooldownMs;
    public final boolean useRapidBan;
    public final String rapidBanCommand;

    public final long graceJoinMs;
    public final long graceTeleportMs;
    public final long graceWorldChangeMs;
    public final long gracePortalMs;
    public final long graceRespawnMs;
    public final long graceVelocityMs;
    public final long graceDamageMs;
    public final long graceExplosionMs;

    public final Set<String> worldBlacklist = new HashSet<>();

    public final boolean flyEnabled;
    public final int flyMaxAirTicks;
    public final int flyMaxAscentTicks;
    public final int flyPunishVl;
    public final boolean flySetback;

    public final boolean speedEnabled;
    public final double speedMaxBps;
    public final int speedPunishVl;
    public final boolean speedSetback;

    public final boolean jesusEnabled;
    public final double jesusMaxBps;
    public final int jesusMinTicks;
    public final int jesusPunishVl;
    public final boolean jesusSetback;

    public final boolean nofallEnabled;
    public final double nofallMinFall;
    public final int nofallPunishVl;
    public final boolean nofallAlertOnly;

    public final boolean reachEnabled;
    public final double reachExtra;
    public final boolean reachPingComp;
    public final int reachPunishVl;

    public final boolean killauraEnabled;
    public final long killauraWindowMs;
    public final int killauraMaxTargets;
    public final int killauraPunishVl;

    public final boolean autoclickerEnabled;
    public final double autoclickerMaxCps;
    public final int autoclickerMinSamples;
    public final double autoclickerMaxDeviationMs;
    public final int autoclickerPunishVl;

    public final boolean fastbreakEnabled;
    public final long fastbreakMinIntervalMs;
    public final int fastbreakPunishVl;
    public final boolean fastbreakCancel;

    public final boolean fastplaceEnabled;
    public final long fastplaceMinIntervalMs;
    public final int fastplaceStreak;
    public final int fastplaceMaxPerSecond;
    public final int fastplacePunishVl;
    public final boolean fastplaceCancel;

    public final boolean scaffoldEnabled;
    public final int scaffoldPunishVl;
    public final boolean scaffoldCancel;

    public final boolean commandSpamEnabled;
    public final int commandSpamMax;
    public final long commandSpamWindowMs;
    public final int commandSpamPunishVl;
    public final boolean commandSpamCancel;

    private final FileConfiguration cfg;

    public Settings(FileConfiguration cfg) {
        this.cfg = cfg;
        prefix = color(cfg.getString("prefix", "&c[&lSentry&fAC&c]&r "));
        alertToConsole = cfg.getBoolean("alerts.to-console", true);
        alertCooldownMs = cfg.getLong("alerts.cooldown-ms", 1200L);
        logFile = cfg.getBoolean("alerts.log-file", true);
        vlDecaySeconds = cfg.getInt("violation.decay-seconds", 60);
        punishCommands = List.copyOf(cfg.getStringList("violation.punish-commands"));
        punishCooldownMs = cfg.getLong("violation.punish-cooldown-ms", 5000L);
        useRapidBan = cfg.getBoolean("violation.use-rapidban", false);
        rapidBanCommand = cfg.getString("violation.rapidban-command", "rapidban {player} {check}");

        graceJoinMs = cfg.getLong("grace.join-ms", 5000L);
        graceTeleportMs = cfg.getLong("grace.teleport-ms", 2000L);
        graceWorldChangeMs = cfg.getLong("grace.world-change-ms", 3000L);
        gracePortalMs = cfg.getLong("grace.portal-ms", 4000L);
        graceRespawnMs = cfg.getLong("grace.respawn-ms", 3000L);
        graceVelocityMs = cfg.getLong("grace.velocity-ms", 1500L);
        graceDamageMs = cfg.getLong("grace.damage-ms", 800L);
        graceExplosionMs = cfg.getLong("grace.explosion-ms", 3000L);

        for (String w : cfg.getStringList("worlds.blacklist")) {
            if (w != null && !w.isEmpty()) worldBlacklist.add(w.toLowerCase(Locale.ROOT));
        }

        flyEnabled = cfg.getBoolean("checks.fly.enabled", true);
        flyMaxAirTicks = cfg.getInt("checks.fly.max-air-ticks", 16);
        flyMaxAscentTicks = cfg.getInt("checks.fly.max-ascent-ticks", 14);
        flyPunishVl = cfg.getInt("checks.fly.punish-vl", 8);
        flySetback = cfg.getBoolean("checks.fly.setback", true);

        speedEnabled = cfg.getBoolean("checks.speed.enabled", true);
        speedMaxBps = cfg.getDouble("checks.speed.max-bps", 7.2);
        speedPunishVl = cfg.getInt("checks.speed.punish-vl", 8);
        speedSetback = cfg.getBoolean("checks.speed.setback", true);

        jesusEnabled = cfg.getBoolean("checks.jesus.enabled", true);
        jesusMaxBps = cfg.getDouble("checks.jesus.max-bps", 6.5);
        jesusMinTicks = cfg.getInt("checks.jesus.min-ticks", 20);
        jesusPunishVl = cfg.getInt("checks.jesus.punish-vl", 10);
        jesusSetback = cfg.getBoolean("checks.jesus.setback", true);

        nofallEnabled = cfg.getBoolean("checks.nofall.enabled", true);
        nofallMinFall = cfg.getDouble("checks.nofall.min-fall-distance", 6.0);
        nofallPunishVl = cfg.getInt("checks.nofall.punish-vl", 6);
        nofallAlertOnly = cfg.getBoolean("checks.nofall.alert-only", true);

        reachEnabled = cfg.getBoolean("checks.reach.enabled", true);
        reachExtra = cfg.getDouble("checks.reach.extra-reach", 0.85);
        reachPingComp = cfg.getBoolean("checks.reach.ping-compensation", true);
        reachPunishVl = cfg.getInt("checks.reach.punish-vl", 5);

        killauraEnabled = cfg.getBoolean("checks.killaura.enabled", true);
        killauraWindowMs = cfg.getLong("checks.killaura.target-window-ms", 600L);
        killauraMaxTargets = cfg.getInt("checks.killaura.max-targets", 2);
        killauraPunishVl = cfg.getInt("checks.killaura.punish-vl", 6);

        autoclickerEnabled = cfg.getBoolean("checks.autoclicker.enabled", true);
        autoclickerMaxCps = cfg.getDouble("checks.autoclicker.max-cps", 19.0);
        autoclickerMinSamples = cfg.getInt("checks.autoclicker.min-samples", 30);
        autoclickerMaxDeviationMs = cfg.getDouble("checks.autoclicker.max-deviation-ms", 10.0);
        autoclickerPunishVl = cfg.getInt("checks.autoclicker.punish-vl", 10);

        fastbreakEnabled = cfg.getBoolean("checks.fastbreak.enabled", true);
        fastbreakMinIntervalMs = cfg.getLong("checks.fastbreak.min-interval-ms", 45L);
        fastbreakPunishVl = cfg.getInt("checks.fastbreak.punish-vl", 6);
        fastbreakCancel = cfg.getBoolean("checks.fastbreak.cancel", true);

        fastplaceEnabled = cfg.getBoolean("checks.fastplace.enabled", true);
        fastplaceMinIntervalMs = cfg.getLong("checks.fastplace.min-interval-ms", 55L);
        fastplaceStreak = cfg.getInt("checks.fastplace.streak", 3);
        fastplaceMaxPerSecond = cfg.getInt("checks.fastplace.max-per-second", 9);
        fastplacePunishVl = cfg.getInt("checks.fastplace.punish-vl", 8);
        fastplaceCancel = cfg.getBoolean("checks.fastplace.cancel", true);

        scaffoldEnabled = cfg.getBoolean("checks.scaffold.enabled", true);
        scaffoldPunishVl = cfg.getInt("checks.scaffold.punish-vl", 6);
        scaffoldCancel = cfg.getBoolean("checks.scaffold.cancel", true);

        commandSpamEnabled = cfg.getBoolean("checks.commandspam.enabled", true);
        commandSpamMax = cfg.getInt("checks.commandspam.max-commands", 8);
        commandSpamWindowMs = cfg.getLong("checks.commandspam.window-seconds", 3L) * 1000L;
        commandSpamPunishVl = cfg.getInt("checks.commandspam.punish-vl", 6);
        commandSpamCancel = cfg.getBoolean("checks.commandspam.cancel", true);
    }

    /** 该适配项在配置中是否开启 */
    public boolean adaptationEnabled(String key) {
        return cfg.getBoolean("adaptations." + key, true);
    }

    public static String color(String s) {
        if (s == null) return "";
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', s);
    }
}
