package com.sentryac.listener;

import com.sentryac.PlayerProfile;
import com.sentryac.SentryAC;
import com.sentryac.Settings;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;

import java.util.Locale;

/**
 * 方块类检测：FastBreak、FastPlace、Scaffold（搭路视角异常）。
 */
public final class BlockListener implements Listener {

    private final SentryAC plugin;

    public BlockListener(SentryAC plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageBlock(BlockDamageEvent e) {
        PlayerProfile prof = plugin.profile(e.getPlayer());
        prof.lastBlockInteractNano = System.nanoTime();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Settings s = plugin.settings();
        if (!s.fastbreakEnabled) return;
        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.SURVIVAL) return;
        PlayerProfile prof = plugin.profile(p);
        prof.lastBlockInteractNano = System.nanoTime();
        if (plugin.exemption().baseExempt(p, prof, "fastbreak")) return;
        if (plugin.adaptations().hasWorldEditSession(p)) return;

        Block block = e.getBlock();
        float hardness;
        try {
            hardness = block.getType().getHardness();
        } catch (Throwable t) {
            hardness = 1.0f;
        }
        // 瞬间可破坏方块（草、花、火把等）不参与计时
        if (hardness <= 0.05f) return;

        long now = System.nanoTime();
        long intervalMs = prof.lastBreakNano == 0 ? Long.MAX_VALUE : (now - prof.lastBreakNano) / 1_000_000L;
        prof.lastBreakNano = now;

        // VeinMiner 连锁挖矿：同 tick 瞬间多块破坏，豁免并宽限
        if (intervalMs < 8 && plugin.adaptations().veinMiner()) {
            prof.breakStreak = 0;
            plugin.exemption().grace(prof, 800);
            return;
        }

        // 按硬度自适应：以原版极限（效率 V + 急迫 II 约 49 倍速）推算理论最快破坏耗时，
        // 再乘 0.6 容差；软方块最低按配置下限（原版客户端 1 tick 最多破坏 1 块 = 50ms）
        double minInterval = Math.max(s.fastbreakMinIntervalMs, hardness * 18.0);
        if (plugin.adaptations().viaActive() && plugin.adaptations().isLegacyClient(p)) {
            minInterval *= 0.8;
        }

        if (intervalMs < minInterval) {
            prof.breakStreak++;
            if (prof.breakStreak >= 3) {
                prof.breakStreak = 0;
                boolean flagged = plugin.violations().flag(p, prof, "fastbreak",
                        String.format(Locale.ROOT, "interval=%dms block=%s hardness=%.2f",
                                intervalMs, block.getType().name(), hardness),
                        s.fastbreakPunishVl, true);
                if (flagged && s.fastbreakCancel) {
                    e.setCancelled(true);
                }
            }
        } else {
            prof.breakStreak = 0;
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Settings s = plugin.settings();
        if (!s.fastplaceEnabled && !s.scaffoldEnabled) return;
        Player p = e.getPlayer();
        PlayerProfile prof = plugin.profile(p);
        prof.lastBlockInteractNano = System.nanoTime();
        if (plugin.exemption().baseExempt(p, prof, "fastplace")) return;
        if (plugin.adaptations().hasWorldEditSession(p)) return;

        long now = System.nanoTime();

        // ---------- Scaffold：抬头却在脚下搭方块 ----------
        if (s.scaffoldEnabled && !plugin.exemption().baseExempt(p, prof, "scaffold")) {
            boolean viaLegacy = plugin.adaptations().viaActive() && plugin.adaptations().isLegacyClient(p);
            if (!viaLegacy) {
                Location ploc = p.getLocation();
                Block placed = e.getBlockPlaced();
                boolean belowPlayer = placed.getY() < ploc.getBlockY()
                        && placed.getX() == ploc.getBlockX() && placed.getZ() == ploc.getBlockZ();
                if (belowPlayer && p.getLocation().getPitch() < -55.0f && !p.isOnGround()) {
                    prof.scaffoldTimes.addLast(now);
                    PlayerProfile.pruneDeque(prof.scaffoldTimes, now - 1_500_000_000L);
                    if (prof.scaffoldTimes.size() >= 3) {
                        prof.scaffoldTimes.clear();
                        boolean flagged = plugin.violations().flag(p, prof, "scaffold",
                                String.format(Locale.ROOT, "pitch=%.1f block=%s", p.getLocation().getPitch(), placed.getType().name()),
                                s.scaffoldPunishVl, true);
                        if (flagged && s.scaffoldCancel) {
                            e.setCancelled(true);
                            return;
                        }
                    }
                }
            }
        }

        // ---------- FastPlace ----------
        if (!s.fastplaceEnabled) return;
        long intervalMs = prof.lastPlaceNano == 0 ? Long.MAX_VALUE : (now - prof.lastPlaceNano) / 1_000_000L;
        prof.lastPlaceNano = now;

        prof.placeTimes.addLast(now);
        PlayerProfile.pruneDeque(prof.placeTimes, now - 1_000_000_000L);
        int perSecond = prof.placeTimes.size();

        double minInterval = s.fastplaceMinIntervalMs;
        if (plugin.adaptations().viaActive() && plugin.adaptations().isLegacyClient(p)) {
            minInterval *= 0.8;
        }

        if (intervalMs < minInterval) prof.placeStreak++;
        else prof.placeStreak = 0;

        if (prof.placeStreak >= s.fastplaceStreak || perSecond > s.fastplaceMaxPerSecond) {
            int streak = prof.placeStreak;
            prof.placeStreak = 0;
            prof.placeTimes.clear();
            boolean flagged = plugin.violations().flag(p, prof, "fastplace",
                    String.format(Locale.ROOT, "interval=%dms streak=%d perSec=%d", intervalMs, streak, perSecond),
                    s.fastplacePunishVl, true);
            if (flagged && s.fastplaceCancel) {
                e.setCancelled(true);
            }
        }
    }
}
