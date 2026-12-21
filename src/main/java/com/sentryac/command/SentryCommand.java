package com.sentryac.command;

import com.sentryac.AdaptationManager;
import com.sentryac.PlayerProfile;
import com.sentryac.SentryAC;
import com.sentryac.Settings;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class SentryCommand implements CommandExecutor, TabCompleter {

    private final SentryAC plugin;

    public SentryCommand(SentryAC plugin) {
        this.plugin = plugin;
    }

    private void msg(CommandSender to, String text) {
        to.sendMessage(Settings.color(plugin.settings().prefix + text));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                plugin.reloadAll();
                msg(sender, "&a配置与插件适配已重载。");
            }
            case "status" -> {
                int online = Bukkit.getOnlinePlayers().size();
                long active = plugin.adaptations().entries().stream()
                        .filter(en -> !en.key.equals("OtherPlugins") && en.installed && en.enabled).count();
                msg(sender, "&7SentryAC &fv" + plugin.getDescription().getVersion()
                        + " &7| 服务端 &f" + Bukkit.getVersion());
                msg(sender, "&7在线玩家 &f" + online + " &7| 有效适配项 &f" + active
                        + " &7| 累计违规 &f" + plugin.violations().totalFlags()
                        + " &7| 累计处罚 &f" + plugin.violations().totalPunishments());
                msg(sender, "&7检查模块: fly=" + onOff(plugin.settings().flyEnabled)
                        + " speed=" + onOff(plugin.settings().speedEnabled)
                        + " jesus=" + onOff(plugin.settings().jesusEnabled)
                        + " nofall=" + onOff(plugin.settings().nofallEnabled));
                msg(sender, "&7          reach=" + onOff(plugin.settings().reachEnabled)
                        + " killaura=" + onOff(plugin.settings().killauraEnabled)
                        + " autoclicker=" + onOff(plugin.settings().autoclickerEnabled)
                        + " fastbreak=" + onOff(plugin.settings().fastbreakEnabled)
                        + " fastplace=" + onOff(plugin.settings().fastplaceEnabled)
                        + " scaffold=" + onOff(plugin.settings().scaffoldEnabled)
                        + " commandspam=" + onOff(plugin.settings().commandSpamEnabled));
            }
            case "adapters" -> {
                msg(sender, "&7插件适配状态（&a已生效 &c未安装/关闭&7）:");
                for (AdaptationManager.Entry en : plugin.adaptations().entries()) {
                    String state = en.installed && en.enabled ? "&a[生效]" : (en.installed ? "&e[配置关闭]" : "&8[未安装]");
                    sender.sendMessage(Settings.color("  " + state + " &f" + en.plugins + " &7- " + en.effect));
                }
            }
            case "alerts" -> {
                if (!(sender instanceof Player p)) {
                    msg(sender, "&c该选项仅玩家可用。");
                    return true;
                }
                PlayerProfile prof = plugin.profile(p);
                prof.alertsDisabled = !prof.alertsDisabled;
                msg(sender, "告警接收: " + (prof.alertsDisabled ? "&c已关闭" : "&a已开启"));
            }
            case "verbose" -> {
                if (!(sender instanceof Player p)) {
                    msg(sender, "&c该选项仅玩家可用。");
                    return true;
                }
                PlayerProfile prof = plugin.profile(p);
                prof.verbose = !prof.verbose;
                msg(sender, "详细调试输出: " + (prof.verbose ? "&a已开启" : "&c已关闭"));
            }
            case "exempt" -> {
                if (!sender.hasPermission("sentryac.exempt")) {
                    msg(sender, "&c你没有权限。");
                    return true;
                }
                if (args.length < 3) {
                    msg(sender, "&c用法: /sac exempt <玩家> <秒数|off>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    msg(sender, "&c玩家不在线。");
                    return true;
                }
                PlayerProfile prof = plugin.profile(target);
                if (args[2].equalsIgnoreCase("off")) {
                    prof.manualExemptUntil = 0;
                    msg(sender, "&a已取消 &f" + target.getName() + " &a的手动豁免。");
                    return true;
                }
                long seconds;
                try {
                    seconds = Long.parseLong(args[2]);
                } catch (NumberFormatException ex) {
                    msg(sender, "&c秒数必须是数字或 off。");
                    return true;
                }
                prof.manualExemptUntil = System.nanoTime() + seconds * 1_000_000_000L;
                msg(sender, "&a已豁免 &f" + target.getName() + " &a" + seconds + " 秒。");
            }
            case "clearvl" -> {
                if (args.length < 2) {
                    msg(sender, "&c用法: /sac clearvl <玩家>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    msg(sender, "&c玩家不在线。");
                    return true;
                }
                PlayerProfile prof = plugin.profile(target);
                prof.vl.clear();
                prof.lastFlagAt.clear();
                prof.lastAlertAt.clear();
                msg(sender, "&a已清空 &f" + target.getName() + " &a的违规等级。");
            }
            case "logs" -> {
                List<String> logs = plugin.violations().recentLogs();
                if (logs.isEmpty()) {
                    msg(sender, "&7暂无违规记录。");
                    return true;
                }
                msg(sender, "&7最近 " + logs.size() + " 条记录:");
                int start = Math.max(0, logs.size() - 15);
                for (int i = start; i < logs.size(); i++) {
                    sender.sendMessage(Settings.color("&8" + logs.get(i)));
                }
            }
            case "gui" -> {
                if (!(sender instanceof Player p)) {
                    msg(sender, "&c图形界面仅玩家可用。");
                    return true;
                }
                plugin.gui().openMain(p);
            }
            case "set" -> {
                if (args.length < 3) {
                    msg(sender, "&c用法: /sac set <配置路径> <值>");
                    return true;
                }
                String path = args[1];
                String raw = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                Object cur = plugin.getConfig().get(path);
                try {
                    if (cur instanceof Boolean) plugin.getConfig().set(path, Boolean.parseBoolean(raw));
                    else if (cur instanceof Integer) plugin.getConfig().set(path, Integer.parseInt(raw));
                    else if (cur instanceof Long) plugin.getConfig().set(path, Long.parseLong(raw));
                    else if (cur instanceof Double) plugin.getConfig().set(path, Double.parseDouble(raw));
                    else plugin.getConfig().set(path, raw);
                    plugin.applyConfigChange();
                    msg(sender, "&a已设置 &f" + path + " &a= &e" + plugin.getConfig().get(path));
                } catch (NumberFormatException ex) {
                    msg(sender, "&c值格式不正确: " + raw);
                }
            }
            case "punish" -> {
                if (args.length < 2) {
                    msg(sender, "&c用法: /sac punish <add|remove|list> [内容]");
                    return true;
                }
                String action = args[1].toLowerCase(Locale.ROOT);
                List<String> list = new ArrayList<>(plugin.getConfig().getStringList("violation.punish-commands"));
                if (action.equals("list")) {
                    msg(sender, "&7处罚命令列表 (" + list.size() + "):");
                    for (int i = 0; i < list.size(); i++) {
                        sender.sendMessage(Settings.color("  &7" + (i + 1) + ". &f" + list.get(i)));
                    }
                } else if (action.equals("add")) {
                    if (args.length < 3) {
                        msg(sender, "&c用法: /sac punish add <命令，支持 {player} {check} {vl}>");
                        return true;
                    }
                    String cmd = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                    list.add(cmd);
                    plugin.getConfig().set("violation.punish-commands", list);
                    plugin.applyConfigChange();
                    msg(sender, "&a已添加处罚命令: &f" + cmd);
                } else if (action.equals("remove")) {
                    if (args.length < 3) {
                        msg(sender, "&c用法: /sac punish remove <序号>");
                        return true;
                    }
                    try {
                        int idx = Integer.parseInt(args[2]) - 1;
                        if (idx < 0 || idx >= list.size()) {
                            msg(sender, "&c序号超出范围。");
                            return true;
                        }
                        String removed = list.remove(idx);
                        plugin.getConfig().set("violation.punish-commands", list);
                        plugin.applyConfigChange();
                        msg(sender, "&a已移除: &f" + removed);
                    } catch (NumberFormatException ex) {
                        msg(sender, "&c序号必须是数字。");
                    }
                } else {
                    msg(sender, "&c用法: /sac punish <add|remove|list> [内容]");
                }
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(Settings.color("&c&lSentryAC &7v" + plugin.getDescription().getVersion() + " 命令:"));
        sender.sendMessage(Settings.color("&c/sac reload &8- &7重载配置与插件适配"));
        sender.sendMessage(Settings.color("&c/sac status &8- &7查看运行状态"));
        sender.sendMessage(Settings.color("&c/sac adapters &8- &7查看插件适配是否生效"));
        sender.sendMessage(Settings.color("&c/sac alerts &8- &7开关告警接收"));
        sender.sendMessage(Settings.color("&c/sac verbose &8- &7开关详细调试输出"));
        sender.sendMessage(Settings.color("&c/sac exempt <玩家> <秒|off> &8- &7临时豁免某玩家"));
        sender.sendMessage(Settings.color("&c/sac clearvl <玩家> &8- &7清空违规等级"));
        sender.sendMessage(Settings.color("&c/sac logs &8- &7查看最近违规记录"));
        sender.sendMessage(Settings.color("&c/sac gui &8- &7打开图形化配置界面"));
        sender.sendMessage(Settings.color("&c/sac set <路径> <值> &8- &7直接修改任意配置项"));
        sender.sendMessage(Settings.color("&c/sac punish <add|remove|list> &8- &7管理处罚命令"));
    }

    private String onOff(boolean b) {
        return b ? "&a开" : "&c关";
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(Arrays.asList(
                    "help", "reload", "status", "adapters", "alerts", "verbose", "exempt", "clearvl", "logs",
                    "gui", "set", "punish"));
            subs.removeIf(s -> !s.startsWith(args[0].toLowerCase(Locale.ROOT)));
            return subs;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("punish")) {
            return new ArrayList<>(Arrays.asList("add", "remove", "list"));
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("exempt") || args[0].equalsIgnoreCase("clearvl"))) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
            names.removeIf(n -> !n.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)));
            return names;
        }
        return new ArrayList<>();
    }
}
