package com.sentryac.listener;

import com.sentryac.PlayerProfile;
import com.sentryac.SentryAC;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.util.Vector;

/**
 * 处理各类合法行为产生的宽限时间，以及摔落伤害标记。
 */
public final class PlayerListener implements Listener {

    private final SentryAC plugin;

    public PlayerListener(SentryAC plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        PlayerProfile prof = plugin.profile(p);
        prof.lastSafe = p.getLocation().clone();
        plugin.exemption().grace(prof, plugin.settings().graceJoinMs);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        plugin.profiles().remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        PlayerProfile prof = plugin.profile(p);
        if (prof.suppressTeleportGrace) {
            prof.resetMovement();
            return;
        }
        long ms = plugin.settings().graceTeleportMs;
        if (e.getCause() == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL
                || e.getCause() == PlayerTeleportEvent.TeleportCause.END_PORTAL
                || e.getCause() == PlayerTeleportEvent.TeleportCause.END_GATEWAY) {
            ms = Math.max(ms, plugin.settings().gracePortalMs);
        }
        plugin.exemption().grace(prof, ms);
        prof.resetMovement();
        if (e.getTo() != null) {
            prof.lastSafe = e.getTo().clone();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent e) {
        PlayerProfile prof = plugin.profile(e.getPlayer());
        plugin.exemption().grace(prof, plugin.settings().graceWorldChangeMs);
        prof.resetMovement();
        prof.lastSafe = e.getPlayer().getLocation().clone();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        PlayerProfile prof = plugin.profile(e.getPlayer());
        plugin.exemption().grace(prof, plugin.settings().graceRespawnMs);
        prof.resetMovement();
        prof.resetFall();
        prof.lastSafe = e.getRespawnLocation().clone();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent e) {
        Vector v = e.getVelocity();
        if (v == null) return;
        double len = Math.sqrt(v.getX() * v.getX() + v.getY() * v.getY() + v.getZ() * v.getZ());
        if (len < 0.08) return;
        PlayerProfile prof = plugin.profile(e.getPlayer());
        plugin.exemption().grace(prof, plugin.settings().graceVelocityMs);
        if (plugin.adaptations().auraSkills()) {
            // AuraSkills 的冲刺/二段跳通常通过直接设置速度实现，额外宽限
            plugin.exemption().grace(prof, plugin.settings().graceVelocityMs + 600);
        }
        if (plugin.adaptations().orbital()) {
            plugin.exemption().grace(prof, plugin.settings().graceExplosionMs + 1000);
        }
        prof.airTicks = 0;
        prof.ascentTicks = 0;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        PlayerProfile prof = plugin.profile(p);
        EntityDamageEvent.DamageCause cause = e.getCause();
        if (cause == EntityDamageEvent.DamageCause.FALL) {
            prof.tookFallDamage = true;
            return;
        }
        if (cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION
                || cause == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION) {
            long ms = plugin.settings().graceExplosionMs;
            if (plugin.adaptations().orbital()) ms += 1000;
            plugin.exemption().grace(prof, ms);
        } else {
            plugin.exemption().grace(prof, plugin.settings().graceDamageMs);
        }
    }
}
