package com.sentryac;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 违规等级（VL）、告警广播、处罚执行与日志。
 */
public final class ViolationManager {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter LOG_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SentryAC plugin;
    private final Deque<String> recentLogs = new ArrayDeque<>();
    private long totalFlags;
    private long totalPunishments;

    public ViolationManager(SentryAC plugin) {
        this.plugin = plugin;
    }

    public long totalFlags() { return totalFlags; }
    public long totalPunishments() { return totalPunishments; }

    public synchronized java.util.List<String> recentLogs() {
        return new java.util.ArrayList<>(recentLogs);
    }

    /**
     * 记录一次违规。
     *
     * @return true 表示本次触发了告警（未被限流）
     */
    public boolean flag(Player player, PlayerProfile prof, String check, String detail, int punishVl, boolean punishable) {
        if (player == null || prof == null || !player.isOnline()) return false;
        Settings s = plugin.settings();
        long nowMs = System.currentTimeMillis();
        long nowNs = System.nanoTime();

        // 限流：同一玩家同一检查在冷却内不重复累计与广播
        Long lastAlert = prof.lastAlertAt.get(check);
        if (lastAlert != null && nowMs - lastAlert < s.alertCooldownMs) return false;
        prof.lastAlertAt.put(check, nowMs);

        // VL 衰减
        Long lastFlag = prof.lastFlagAt.get(check);
        int vl = prof.vl.getOrDefault(check, 0);
        if (lastFlag != null && nowMs - lastFlag > s.vlDecaySeconds * 1000L) {
            vl = 0;
        }
        vl++;
        prof.vl.put(check, vl);
        prof.lastFlagAt.put(check, nowMs);
        totalFlags++;

        String line = Settings.color(s.prefix + "&c" + player.getName() + " &7failed &f" + check
                + " &8[&7VL " + vl + "&8] &8- &7" + detail);
        String plain = "[" + LocalDateTime.now().format(TIME_FMT) + "] " + player.getName()
                + " failed " + check + " (VL " + vl + ") - " + detail;

        // 广播
        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (!staff.hasPermission("sentryac.alerts")) continue;
            PlayerProfile sp = plugin.profile(staff);
            if (sp != null && sp.alertsDisabled) continue;
            staff.sendMessage(line);
        }
        if (s.alertToConsole) {
            Bukkit.getConsoleSender().sendMessage(line);
        }
        if (s.logFile) {
            writeLog(plain);
        }
        synchronized (this) {
            recentLogs.addLast(plain);
            while (recentLogs.size() > 60) recentLogs.pollFirst();
        }

        // 详细调试（verbose 管理员）
        if (prof.verbose) {
            // 当前玩家自己不接收自己的 verbose，由管理员通过 /sac verbose 订阅其他玩家时开启
        }
        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (!staff.hasPermission("sentryac.alerts")) continue;
            PlayerProfile sp = plugin.profile(staff);
            if (sp != null && sp.verbose && staff != player) {
                staff.sendMessage(Settings.color("&8[DEBUG] &7" + player.getName() + " -> " + detail
                        + " &8(now=" + nowNs / 1_000_000L + "ms)"));
            }
        }

        // 处罚
        if (punishable && vl >= punishVl && nowNs >= prof.punishCooldownUntil) {
            punish(player, prof, check, vl);
        }
        return true;
    }

    private void punish(Player player, PlayerProfile prof, String check, int vl) {
        Settings s = plugin.settings();
        totalPunishments++;
        prof.vl.put(check, 0);
        prof.punishCooldownUntil = System.nanoTime() + s.punishCooldownMs * 1_000_000L;

        java.util.List<String> commands;
        if (s.useRapidBan && plugin.adaptations().rapidBan()) {
            commands = java.util.List.of(s.rapidBanCommand);
        } else if (s.punishCommands.isEmpty()) {
            commands = java.util.List.of("kick {player} Unfair advantage detected ({check})");
        } else {
            commands = s.punishCommands;
        }
        for (String raw : commands) {
            if (raw == null || raw.isBlank()) continue;
            String cmd = raw.replace("{player}", player.getName())
                    .replace("{check}", check)
                    .replace("{vl}", String.valueOf(vl));
            try {
                Bukkit.getScheduler().runTask(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd));
            } catch (Throwable t) {
                plugin.getLogger().warning("执行处罚命令失败: " + cmd + " (" + t.getMessage() + ")");
            }
        }
        plugin.getLogger().info(player.getName() + " 触发处罚 (" + check + ", VL " + vl + ")");
    }

    private synchronized void writeLog(String plain) {
        try {
            File dir = new File(plugin.getDataFolder(), "logs");
            if (!dir.exists() && !dir.mkdirs()) return;
            File file = new File(dir, "alerts.log");
            try (PrintWriter out = new PrintWriter(new FileWriter(file, true))) {
                out.println(LocalDateTime.now().format(LOG_FMT) + " " + plain);
            }
        } catch (Throwable ignored) {
        }
    }
}
