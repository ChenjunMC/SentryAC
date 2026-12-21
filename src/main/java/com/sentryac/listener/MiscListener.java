package com.sentryac.listener;

import com.sentryac.PlayerProfile;
import com.sentryac.SentryAC;
import com.sentryac.Settings;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

/**
 * 其它检测：命令刷屏。
 */
public final class MiscListener implements Listener {

    private final SentryAC plugin;

    public MiscListener(SentryAC plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Settings s = plugin.settings();
        if (!s.commandSpamEnabled) return;
        Player p = e.getPlayer();
        PlayerProfile prof = plugin.profile(p);
        if (plugin.exemption().baseExempt(p, prof, "commandspam")) return;

        long now = System.nanoTime();
        prof.commandTimes.addLast(now);
        PlayerProfile.pruneDeque(prof.commandTimes, now - s.commandSpamWindowMs * 1_000_000L);
        if (prof.commandTimes.size() > s.commandSpamMax) {
            int count = prof.commandTimes.size();
            prof.commandTimes.clear();
            String cmd = e.getMessage();
            if (cmd.length() > 32) cmd = cmd.substring(0, 32) + "...";
            boolean flagged = plugin.violations().flag(p, prof, "commandspam",
                    "count=" + count + " cmd=" + cmd, s.commandSpamPunishVl, true);
            if (flagged && s.commandSpamCancel) {
                e.setCancelled(true);
            }
        }
    }
}
