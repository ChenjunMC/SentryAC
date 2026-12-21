package com.sentryac.listener;

import com.sentryac.PlayerProfile;
import com.sentryac.SentryAC;
import com.sentryac.Settings;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 战斗类检测：Reach、KillAura（多目标/背击）、AutoClicker。
 */
public final class CombatListener implements Listener {

    private final SentryAC plugin;

    public CombatListener(SentryAC plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        if (!(e.getEntity() instanceof LivingEntity victim)) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (plugin.adaptations().isShopkeeperNpc(victim)) return;

        PlayerProfile prof = plugin.profile(p);
        Settings s = plugin.settings();
        if (p.isInsideVehicle() || p.isRiptiding() || p.isGliding()) return;

        Location eye = p.getEyeLocation();

        // ---------- Reach ----------
        if (s.reachEnabled && !plugin.exemption().baseExempt(p, prof, "reach")) {
            BoundingBox box = victim.getBoundingBox();
            double dist = distanceToBox(eye.toVector(), box);
            double attr = 3.0;
            try {
                AttributeInstance inst = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
                if (inst != null) attr = inst.getValue();
            } catch (Throwable ignored) {
            }
            double threshold = attr + s.reachExtra + plugin.adaptations().reachBonus(p);
            if (s.reachPingComp) {
                threshold += Math.min(0.8, Math.max(0, p.getPing()) / 1000.0 * 2.0);
            }
            if (dist > threshold) {
                plugin.violations().flag(p, prof, "reach",
                        String.format(Locale.ROOT, "dist=%.2f max=%.2f target=%s", dist, threshold, victim.getType().name()),
                        s.reachPunishVl, true);
            }
        }

        // ---------- KillAura ----------
        if (s.killauraEnabled && !plugin.exemption().baseExempt(p, prof, "killaura")) {
            long now = System.currentTimeMillis();
            // 多目标
            Iterator<Map.Entry<UUID, Long>> it = prof.recentTargets.entrySet().iterator();
            while (it.hasNext()) {
                if (now - it.next().getValue() > s.killauraWindowMs) it.remove();
            }
            prof.recentTargets.put(victim.getUniqueId(), now);
            if (prof.recentTargets.size() > s.killauraMaxTargets) {
                plugin.violations().flag(p, prof, "killaura",
                        "multi-target=" + prof.recentTargets.size() + " in " + s.killauraWindowMs + "ms",
                        s.killauraPunishVl, true);
            }

            // 背击（取碰撞箱离眼睛最近的点，避免大体型生物碰撞箱误判）
            Vector closest = closestPoint(eye.toVector(), victim.getBoundingBox());
            Vector toTarget = closest.clone().subtract(eye.toVector());
            double horizDist = Math.hypot(toTarget.getX(), toTarget.getZ());
            if (horizDist > 0.3) {
                Vector look = p.getLocation().getDirection();
                look.setY(0);
                if (look.lengthSquared() > 0.01) {
                    look.normalize();
                    Vector dir = toTarget.clone().setY(0).normalize();
                    double dot = look.dot(dir);
                    if (dot < -0.15) {
                        plugin.violations().flag(p, prof, "killaura",
                                String.format(Locale.ROOT, "back-hit angle=%.0f°", Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot))))),
                                s.killauraPunishVl, true);
                    }
                }
            }
        }

        // ---------- AutoClicker（基于真实攻击事件，避免连续挖方块挥臂误判） ----------
        if (s.autoclickerEnabled && !plugin.exemption().baseExempt(p, prof, "autoclicker")) {
            long nowNs = System.nanoTime();
            prof.swingTimes.addLast(nowNs);
            long cutoff = nowNs - 3_000_000_000L;
            while (prof.swingTimes.size() > 40 || (!prof.swingTimes.isEmpty() && prof.swingTimes.peekFirst() < cutoff)) {
                prof.swingTimes.pollFirst();
            }
            if (prof.swingTimes.size() >= s.autoclickerMinSamples) {
                long first = prof.swingTimes.peekFirst();
                long last = prof.swingTimes.peekLast();
                long spanNs = last - first;
                if (spanNs > 0) {
                    int count = prof.swingTimes.size();
                    double cps = (count - 1) * 1_000_000_000.0 / spanNs;
                    if (cps > s.autoclickerMaxCps) {
                        double[] intervals = new double[count - 1];
                        double sum = 0;
                        int idx = 0;
                        long prev = -1;
                        for (long t : prof.swingTimes) {
                            if (prev != -1) {
                                double ms = (t - prev) / 1_000_000.0;
                                intervals[idx++] = ms;
                                sum += ms;
                            }
                            prev = t;
                        }
                        double mean = sum / intervals.length;
                        double variance = 0;
                        for (double v : intervals) variance += (v - mean) * (v - mean);
                        double deviation = Math.sqrt(variance / intervals.length);
                        if (deviation <= s.autoclickerMaxDeviationMs) {
                            prof.swingTimes.clear();
                            plugin.violations().flag(p, prof, "autoclicker",
                                    String.format(Locale.ROOT, "cps=%.1f dev=%.1fms", cps, deviation),
                                    s.autoclickerPunishVl, true);
                        }
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent e) {
        if (e.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Settings s = plugin.settings();
        if (!s.autoclickerEnabled) return;
        Player p = e.getPlayer();
        PlayerProfile prof = plugin.profile(p);
        if (plugin.exemption().baseExempt(p, prof, "autoclicker")) return;

        long now = System.nanoTime();
        // 正在挖方块时客户端每 tick 都会挥臂（固定 20 CPS），不能计入连点统计
        if (p.getTargetBlockExact(4) != null) return;
        if (prof.lastBlockInteractNano != 0 && now - prof.lastBlockInteractNano < 800_000_000L) return;

        prof.swingTimes.addLast(now);
        long cutoff = now - 3_000_000_000L;
        while (prof.swingTimes.size() > 40 || (!prof.swingTimes.isEmpty() && prof.swingTimes.peekFirst() < cutoff)) {
            prof.swingTimes.pollFirst();
        }
        if (prof.swingTimes.size() < s.autoclickerMinSamples) return;

        long first = prof.swingTimes.peekFirst();
        long last = prof.swingTimes.peekLast();
        long spanNs = last - first;
        if (spanNs <= 0) return;
        int count = prof.swingTimes.size();
        double cps = (count - 1) * 1_000_000_000.0 / spanNs;
        if (cps <= s.autoclickerMaxCps) return;

        double[] intervals = new double[count - 1];
        double sum = 0;
        int idx = 0;
        long prev = -1;
        for (long t : prof.swingTimes) {
            if (prev != -1) {
                double ms = (t - prev) / 1_000_000.0;
                intervals[idx++] = ms;
                sum += ms;
            }
            prev = t;
        }
        double mean = sum / intervals.length;
        double variance = 0;
        for (double v : intervals) variance += (v - mean) * (v - mean);
        double deviation = Math.sqrt(variance / intervals.length);

        if (deviation <= s.autoclickerMaxDeviationMs) {
            prof.swingTimes.clear();
            plugin.violations().flag(p, prof, "autoclicker",
                    String.format(Locale.ROOT, "cps=%.1f dev=%.1fms", cps, deviation),
                    s.autoclickerPunishVl, true);
        }
    }

    /** 取 AABB 上离点最近的点 */
    private static Vector closestPoint(Vector point, BoundingBox box) {
        return new Vector(
                Math.max(box.getMinX(), Math.min(point.getX(), box.getMaxX())),
                Math.max(box.getMinY(), Math.min(point.getY(), box.getMaxY())),
                Math.max(box.getMinZ(), Math.min(point.getZ(), box.getMaxZ()))
        );
    }

    /** 点到 AABB 的最短距离（取眼睛到目标碰撞箱的距离，等效原版攻击命中距离） */
    private static double distanceToBox(Vector point, BoundingBox box) {
        double dx = Math.max(Math.max(box.getMinX() - point.getX(), 0), point.getX() - box.getMaxX());
        double dy = Math.max(Math.max(box.getMinY() - point.getY(), 0), point.getY() - box.getMaxY());
        double dz = Math.max(Math.max(box.getMinZ() - point.getZ(), 0), point.getZ() - box.getMaxZ());
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
