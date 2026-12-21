package com.sentryac;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import java.util.Locale;

/**
 * 统一豁免 / 回拉逻辑。
 */
public final class ExemptionManager {

    private final SentryAC plugin;

    public ExemptionManager(SentryAC plugin) {
        this.plugin = plugin;
    }

    public void grace(PlayerProfile prof, long millis) {
        if (millis <= 0) return;
        long until = System.nanoTime() + millis * 1_000_000L;
        if (until > prof.graceUntil) prof.graceUntil = until;
    }

    public void grace(Player p, long millis) {
        PlayerProfile prof = plugin.profile(p);
        if (prof != null) grace(prof, millis);
    }

    /** 通用豁免：权限、世界黑名单、宽限时间、手动豁免、模式、全局适配 */
    public boolean baseExempt(Player p, PlayerProfile prof, String check) {
        if (prof == null) return true;
        if (p.hasPermission("sentryac.bypass") || p.hasPermission("sentryac.bypass." + check)) return true;
        if (p.hasPermission("sentryac.exempt")) return true;
        if (plugin.settings().worldBlacklist.contains(p.getWorld().getName().toLowerCase(Locale.ROOT))) return true;
        GameMode gm = p.getGameMode();
        if (gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR) return true;
        long now = System.nanoTime();
        if (now < prof.graceUntil || now < prof.manualExemptUntil) return true;
        if (plugin.adaptations().isGloballyExempt(p)) return true;
        return false;
    }

    /** 移动类检查额外豁免：飞行、鞘翅、载具、坐下、游泳、激流、缓慢/漂浮等 */
    public boolean movementExempt(Player p, PlayerProfile prof) {
        if (baseExempt(p, prof, "movement")) return true;
        if (p.isFlying() || p.isGliding() || p.isInsideVehicle() || p.isRiptiding()) return true;
        if (!p.isOnline()) return true;
        if (plugin.adaptations().isSitting(p)) return true;
        if (p.getPose() == org.bukkit.entity.Pose.SWIMMING) return true;
        if (p.hasPotionEffect(PotionEffectType.LEVITATION)) return true;
        return false;
    }

    /** 将玩家回拉到最近一次安全地面位置 */
    public void setback(Player p, PlayerProfile prof) {
        Location safe = prof.lastSafe;
        if (safe == null || safe.getWorld() == null) return;
        if (safe.getWorld() != p.getWorld()) return;
        // 目标位置已被方块占据则放弃回拉，避免把玩家卡进方块
        if (safe.getBlock().getType().isSolid() || safe.clone().add(0, 1, 0).getBlock().getType().isSolid()) return;
        long now = System.nanoTime();
        if (now - prof.lastSetbackNano < 600_000_000L) return;
        prof.lastSetbackNano = now;
        prof.suppressTeleportGrace = true;
        try {
            p.teleport(safe);
        } catch (Throwable ignored) {
        } finally {
            prof.suppressTeleportGrace = false;
        }
        p.setFallDistance(0f);
        prof.resetMovement();
        prof.fallDistance = 0;
    }
}
