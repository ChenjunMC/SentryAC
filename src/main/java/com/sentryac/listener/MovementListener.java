package com.sentryac.listener;

import com.sentryac.PlayerProfile;
import com.sentryac.SentryAC;
import com.sentryac.Settings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.Locale;

/**
 * 移动类检测：Fly(悬停/持续上升)、Speed、Jesus(水面行走)、NoFall(落地无伤)。
 */
public final class MovementListener implements Listener {

    private final SentryAC plugin;

    public MovementListener(SentryAC plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null) return;

        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        if (dx == 0 && dy == 0 && dz == 0) return;

        Player p = e.getPlayer();
        PlayerProfile prof = plugin.profile(p);
        Settings s = plugin.settings();
        long now = System.nanoTime();
        boolean onGround = p.isOnGround();
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        // 记录最近一次安全落脚点
        if (onGround && horizontal < 3.0 && isSafeStand(to)) {
            prof.lastSafe = to.clone();
        }

        if (plugin.exemption().movementExempt(p, prof)) {
            prof.resetMovement();
            prof.fallDistance = 0;
            prof.tookFallDamage = false;
            prof.lastMoveNano = now;
            return;
        }

        // ================= Fly / Speed / Jesus =================
        if (s.flyEnabled) checkFly(p, prof, s, dy, onGround);

        if (s.speedEnabled) checkSpeed(p, prof, s, to, horizontal, now);

        if (s.jesusEnabled) checkJesus(p, prof, s, to, horizontal, now);
        else prof.lastMoveNano = now;

        // ================= NoFall =================
        if (s.nofallEnabled) checkNoFall(p, prof, s, to, dy, onGround);
    }

    // ------------------------------------------------------------------
    // Fly
    // ------------------------------------------------------------------
    private void checkFly(Player p, PlayerProfile prof, Settings s, double dy, boolean onGround) {
        if (plugin.exemption().baseExempt(p, prof, "fly")) {
            prof.airTicks = 0;
            prof.ascentTicks = 0;
            return;
        }
        boolean inLiquid = p.isInWater() || p.isInLava()
                || isMaterialAt(p.getLocation(), Material.POWDER_SNOW);
        boolean climbing = p.isClimbing();
        boolean inWeb = isMaterialAt(p.getLocation(), Material.COBWEB);
        boolean levitation = p.hasPotionEffect(PotionEffectType.LEVITATION);
        boolean slowFalling = p.hasPotionEffect(PotionEffectType.SLOW_FALLING);
        boolean bounce = isBounceColumn(p.getLocation());

        if (onGround || inLiquid || climbing || inWeb || levitation || slowFalling || bounce
                || p.isGliding() || p.isInsideVehicle() || p.isRiptiding()) {
            prof.airTicks = 0;
            prof.ascentTicks = 0;
            return;
        }

        prof.airTicks++;
        if (dy > 0.01) {
            prof.ascentTicks++;
        } else if (dy < -0.02) {
            prof.ascentTicks = Math.max(0, prof.ascentTicks - 1);
        }

        int jumpBoost = 0;
        PotionEffect jb = p.getPotionEffect(PotionEffectType.JUMP_BOOST);
        if (jb != null) jumpBoost = (jb.getAmplifier() + 1) * 4;

        int maxAir = s.flyMaxAirTicks + jumpBoost + plugin.adaptations().flyAirBonus(p);
        int maxAscent = s.flyMaxAscentTicks + jumpBoost + plugin.adaptations().flyAirBonus(p) / 2;

        // 悬停：空中超时且垂直速度接近 0（服务端可能合并微小移动包，因此留出 ± 偏置）
        if (prof.airTicks > maxAir && dy > -0.25 && dy < 0.16) {
            if (flag(p, prof, "fly", String.format(Locale.ROOT, "hover air=%d dy=%.2f", prof.airTicks, dy),
                    s.flyPunishVl) && s.flySetback) {
                plugin.exemption().setback(p, prof);
                return;
            }
        }
        // 持续上升：排除普通跳跃抛物线
        if (prof.airTicks > 3 && prof.ascentTicks > maxAscent && dy >= 0.0) {
            if (flag(p, prof, "fly", String.format(Locale.ROOT, "ascend ticks=%d dy=%.2f", prof.ascentTicks, dy),
                    s.flyPunishVl) && s.flySetback) {
                plugin.exemption().setback(p, prof);
            }
        }
    }

    // ------------------------------------------------------------------
    // Speed
    // ------------------------------------------------------------------
    private void checkSpeed(Player p, PlayerProfile prof, Settings s, Location to, double horizontal, long now) {
        long dt = now - prof.lastMoveNano;
        prof.lastMoveNano = now;

        if (plugin.exemption().baseExempt(p, prof, "speed")) {
            prof.speedDist = 0;
            prof.speedTimeNano = 0;
            return;
        }
        if (p.isFlying() || p.isGliding() || p.isInsideVehicle() || p.isRiptiding()) {
            prof.speedDist = 0;
            prof.speedTimeNano = 0;
            return;
        }
        if (dt <= 0 || dt > 400_000_000L) {
            prof.speedDist = 0;
            prof.speedTimeNano = 0;
            return;
        }
        // 服务器卡顿时移动包会成批到达（dt 极小），跳过这些样本避免速度被虚高
        if (dt < 10_000_000L) return;
        if (p.isInWater() || p.isInLava() || p.isClimbing() || p.isSwimming()
                || p.hasPotionEffect(PotionEffectType.LEVITATION)
                || isMaterialAt(p.getLocation(), Material.COBWEB)
                || isMaterialAt(p.getLocation(), Material.BUBBLE_COLUMN)
                || isMaterialAt(p.getLocation(), Material.POWDER_SNOW)) {
            prof.speedDist = 0;
            prof.speedTimeNano = 0;
            return;
        }

        prof.speedDist += horizontal;
        prof.speedTimeNano += dt;
        if (prof.speedTimeNano < 150_000_000L) return;

        double bps = prof.speedDist / (prof.speedTimeNano / 1_000_000_000.0);
        prof.speedDist = 0;
        prof.speedTimeNano = 0;

        double mult = plugin.adaptations().speedMultiplier(p);

        Block below = to.getWorld().getBlockAt(to.getBlockX(), (int) Math.floor(to.getY() - 0.2), to.getBlockZ());
        Material belowType = below.getType();
        if (belowType == Material.ICE || belowType == Material.PACKED_ICE
                || belowType == Material.BLUE_ICE || belowType == Material.FROSTED_ICE) {
            mult *= 2.2;
        } else if (belowType == Material.SOUL_SAND || belowType == Material.SOUL_SOIL) {
            mult *= 1.6; // 灵魂疾行
        }

        PotionEffect speed = p.getPotionEffect(PotionEffectType.SPEED);
        if (speed != null) {
            mult *= 1.0 + 0.2 * (speed.getAmplifier() + 1);
        }

        double threshold = s.speedMaxBps * mult;
        if (bps > threshold) {
            if (flag(p, prof, "speed", String.format(Locale.ROOT, "bps=%.2f max=%.2f", bps, threshold),
                    s.speedPunishVl) && s.speedSetback) {
                plugin.exemption().setback(p, prof);
            }
        }
    }

    // ------------------------------------------------------------------
    // Jesus（水面行走）
    // ------------------------------------------------------------------
    private void checkJesus(Player p, PlayerProfile prof, Settings s, Location to, double horizontal, long now) {
        if (plugin.exemption().baseExempt(p, prof, "jesus")) {
            prof.waterDist = 0;
            prof.waterTimeNano = 0;
            prof.waterSurfaceTicks = 0;
            return;
        }
        boolean surface = p.isInWater() && !p.isOnGround() && !p.isSwimming() && !p.isFlying()
                && !p.isInsideVehicle() && !p.isRiptiding()
                && !p.hasPotionEffect(PotionEffectType.DOLPHINS_GRACE)
                && !p.hasPotionEffect(PotionEffectType.LEVITATION);
        if (surface) {
            Block below1 = to.clone().subtract(0, 0.1, 0).getBlock();
            Block below2 = to.clone().subtract(0, 1.2, 0).getBlock();
            surface = below1.isLiquid() && below2.isLiquid();
        }
        if (!surface) {
            prof.waterDist = 0;
            prof.waterTimeNano = 0;
            prof.waterSurfaceTicks = 0;
            return;
        }
        // 独立计时：使用 waterTimeNano 累计
        prof.waterDist += horizontal;
        if (prof.waterTimeNano == 0) {
            prof.waterTimeNano = now;
            return;
        }
        long elapsed = now - prof.waterTimeNano;
        if (elapsed < 100_000_000L) return;
        double bps = prof.waterDist / (elapsed / 1_000_000_000.0);
        prof.waterDist = 0;
        prof.waterTimeNano = now;

        double threshold = s.jesusMaxBps * (plugin.adaptations().speedMultiplier(p) > 1.05 ? 1.15 : 1.0);
        if (bps > threshold) {
            prof.waterSurfaceTicks++;
            if (prof.waterSurfaceTicks >= s.jesusMinTicks) {
                prof.waterSurfaceTicks = 0;
                if (flag(p, prof, "jesus", String.format(Locale.ROOT, "water-bps=%.2f", bps), s.jesusPunishVl)
                        && s.jesusSetback) {
                    plugin.exemption().setback(p, prof);
                }
            }
        } else {
            prof.waterSurfaceTicks = Math.max(0, prof.waterSurfaceTicks - 1);
        }
    }

    // ------------------------------------------------------------------
    // NoFall
    // ------------------------------------------------------------------
    private void checkNoFall(Player p, PlayerProfile prof, Settings s, Location to, double dy, boolean onGround) {
        if (plugin.exemption().baseExempt(p, prof, "nofall")) {
            prof.fallDistance = 0;
            prof.tookFallDamage = false;
            return;
        }
        boolean resetTerrain = p.isInWater() || p.isInLava() || p.isClimbing() || p.isGliding()
                || p.isRiptiding() || p.isInsideVehicle() || p.isSwimming()
                || p.hasPotionEffect(PotionEffectType.LEVITATION)
                || p.hasPotionEffect(PotionEffectType.SLOW_FALLING)
                || isInPowderSnow(p);
        if (resetTerrain) {
            prof.fallDistance = 0;
            prof.tookFallDamage = false;
            return;
        }
        // 独立统计下落距离，不依赖客户端 onGround 标志（NoFall 正是伪造 onGround 重置服务端摔落距离）
        if (dy < 0) {
            prof.fallDistance += -dy;
        } else if (dy > 0) {
            prof.fallDistance = Math.max(0, prof.fallDistance - dy);
        }
        if (isActualGround(to)) {
            double fall = prof.fallDistance;
            boolean damaged = prof.tookFallDamage;
            prof.fallDistance = 0;
            if (fall >= s.nofallMinFall && !damaged && !landedSafely(to)) {
                prof.pendingFallCheck = true;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!p.isOnline()) return;
                    PlayerProfile current = plugin.profileOrNull(p.getUniqueId());
                    if (current == null) return;
                    boolean took = current.tookFallDamage;
                    current.tookFallDamage = false;
                    current.pendingFallCheck = false;
                    if (!took) {
                        plugin.violations().flag(p, current, "nofall",
                                String.format(Locale.ROOT, "fall=%.1f blocks, no damage", fall),
                                s.nofallPunishVl, !s.nofallAlertOnly);
                    }
                }, 3L);
            } else {
                prof.tookFallDamage = false;
            }
        }
    }

    /** 脚下 0.2 格内是否有实体方块（判断真正落地，而非客户端伪造 onGround） */
    private boolean isActualGround(Location loc) {
        Block below = loc.clone().subtract(0, 0.2, 0).getBlock();
        return below.getType().isSolid();
    }

    /** 某些方块/结构会抵消或避免摔落伤害 */
    private boolean landedSafely(Location loc) {
        for (int ox = -1; ox <= 1; ox++) {
            for (int oz = -1; oz <= 1; oz++) {
                for (int oy = -1; oy <= 0; oy++) {
                    Block b = loc.getWorld().getBlockAt(loc.getBlockX() + ox, loc.getBlockY() + oy, loc.getBlockZ() + oz);
                    Material m = b.getType();
                    if (m == Material.SLIME_BLOCK || m == Material.HAY_BLOCK || m == Material.HONEY_BLOCK
                            || m == Material.COBWEB || m == Material.SWEET_BERRY_BUSH
                            || m == Material.POWDER_SNOW || m == Material.WATER
                            || m == Material.SCAFFOLDING || m == Material.BIG_DRIPLEAF
                            || m == Material.LADDER || m == Material.VINE || m == Material.CAKE
                            || m.name().endsWith("_BED")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isSafeStand(Location loc) {
        try {
            Block feet = loc.getBlock();
            Block head = loc.clone().add(0, 1, 0).getBlock();
            Block below = loc.clone().subtract(0, 0.2, 0).getBlock();
            Material belowType = below.getType();
            if (!belowType.isSolid() || belowType == Material.MAGMA_BLOCK || belowType == Material.CACTUS) return false;
            if (feet.isLiquid() || head.isLiquid()) return false;
            return !feet.getType().isSolid() && !head.getType().isSolid();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean isMaterialAt(Location loc, Material material) {
        return loc.getBlock().getType() == material;
    }

    /** 粘液块 / 床会弹起玩家，弹跳期间不算 Fly */
    private boolean isBounceColumn(Location loc) {
        for (int dy = 1; dy <= 6; dy++) {
            Material m = loc.getWorld().getBlockAt(loc.getBlockX(), loc.getBlockY() - dy, loc.getBlockZ()).getType();
            if (m == Material.SLIME_BLOCK || m.name().endsWith("_BED")) return true;
        }
        return false;
    }

    private boolean isInPowderSnow(Player p) {
        return isMaterialAt(p.getLocation(), Material.POWDER_SNOW)
                || isMaterialAt(p.getLocation().clone().add(0, 1, 0), Material.POWDER_SNOW);
    }

    private boolean flag(Player p, PlayerProfile prof, String check, String detail, int punishVl) {
        return plugin.violations().flag(p, prof, check, detail, punishVl, true);
    }

    // 未使用但保留便于扩展
    @SuppressWarnings("unused")
    private static Vector zero() {
        return new Vector();
    }
}
