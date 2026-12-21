package com.sentryac.gui;

import com.sentryac.AdaptationManager;
import com.sentryac.SentryAC;
import com.sentryac.Settings;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * 图形化配置界面：/sac gui
 * 支持开关检测、点击调参、切换插件适配、编辑宽限时间、处罚设置、世界黑白名单。
 */
public final class GuiManager implements Listener {

    private final SentryAC plugin;
    private final DecimalFormat fmt = new DecimalFormat("0.###");

    private enum KnobType { BOOL, INT, LONG, DOUBLE }

    private record Knob(String path, String label, KnobType type, double step, double min, double max, String unit) {}

    private record CheckMeta(String key, String title, Material icon, List<String> desc, List<Knob> knobs) {}

    private final List<CheckMeta> checks = new ArrayList<>();
    private final Map<String, Knob> graceKnobs = new LinkedHashMap<>();
    private final Map<String, Knob> violationKnobs = new LinkedHashMap<>();

    public GuiManager(SentryAC plugin) {
        this.plugin = plugin;
        initMeta();
    }

    private void initMeta() {
        checks.add(new CheckMeta("fly", "飞行/悬停检测", Material.FEATHER,
                List.of("&7检测空中悬停与无跳跃效果持续上升"),
                List.of(knob("checks.fly.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.fly.max-air-ticks", "最大滞空 tick", KnobType.INT, 2, 4, 80, "tick"),
                        knob("checks.fly.max-ascent-ticks", "最大持续上升", KnobType.INT, 1, 4, 80, "tick"),
                        knob("checks.fly.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"),
                        knob("checks.fly.setback", "触发回拉", KnobType.BOOL))));

        checks.add(new CheckMeta("speed", "移速检测", Material.SUGAR,
                List.of("&7检测异常水平移速，自动计算药水/冰面/适配倍率"),
                List.of(knob("checks.speed.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.speed.max-bps", "最大速度", KnobType.DOUBLE, 0.2, 3, 30, "格/秒"),
                        knob("checks.speed.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"),
                        knob("checks.speed.setback", "触发回拉", KnobType.BOOL))));

        checks.add(new CheckMeta("jesus", "水面行走检测", Material.WATER_BUCKET,
                List.of("&7检测在水面持续高速移动"),
                List.of(knob("checks.jesus.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.jesus.max-bps", "水面速度阈值", KnobType.DOUBLE, 0.5, 2, 20, "格/秒"),
                        knob("checks.jesus.min-ticks", "持续窗口数", KnobType.INT, 2, 4, 100, "窗口"),
                        knob("checks.jesus.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"),
                        knob("checks.jesus.setback", "触发回拉", KnobType.BOOL))));

        checks.add(new CheckMeta("nofall", "摔落免伤检测", Material.ELYTRA,
                List.of("&7高处落地无摔落伤害（可设为仅告警）"),
                List.of(knob("checks.nofall.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.nofall.min-fall-distance", "最小掉落高度", KnobType.DOUBLE, 0.5, 2, 50, "格"),
                        knob("checks.nofall.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"),
                        knob("checks.nofall.alert-only", "仅告警不处罚", KnobType.BOOL))));

        checks.add(new CheckMeta("reach", "攻击距离检测", Material.ARROW,
                List.of("&7基于实体交互距离属性计算的原版距离判定"),
                List.of(knob("checks.reach.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.reach.extra-reach", "额外容差", KnobType.DOUBLE, 0.05, 0, 3, "格"),
                        knob("checks.reach.ping-compensation", "延迟补偿", KnobType.BOOL),
                        knob("checks.reach.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"))));

        checks.add(new CheckMeta("killaura", "杀戮光环检测", Material.IRON_SWORD,
                List.of("&7检测短时间多目标切换与背后命中"),
                List.of(knob("checks.killaura.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.killaura.target-window-ms", "多目标窗口", KnobType.LONG, 100, 100, 3000, "ms"),
                        knob("checks.killaura.max-targets", "允许最大目标数", KnobType.INT, 1, 1, 10, "个"),
                        knob("checks.killaura.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"))));

        checks.add(new CheckMeta("autoclicker", "连点器检测", Material.REPEATER,
                List.of("&7基于真实攻击事件的高 CPS + 低方差检测"),
                List.of(knob("checks.autoclicker.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.autoclicker.max-cps", "CPS 阈值", KnobType.DOUBLE, 0.5, 8, 40, "CPS"),
                        knob("checks.autoclicker.min-samples", "采样数量", KnobType.INT, 2, 10, 40, "次"),
                        knob("checks.autoclicker.max-deviation-ms", "最大标准差", KnobType.DOUBLE, 1, 0.5, 50, "ms"),
                        knob("checks.autoclicker.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"))));

        checks.add(new CheckMeta("fastbreak", "快速挖掘检测", Material.DIAMOND_PICKAXE,
                List.of("&7检测连续瞬间破坏方块，自动适配连锁挖矿/创世神"),
                List.of(knob("checks.fastbreak.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.fastbreak.min-interval-ms", "最小间隔", KnobType.LONG, 5, 10, 300, "ms"),
                        knob("checks.fastbreak.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"),
                        knob("checks.fastbreak.cancel", "取消破坏事件", KnobType.BOOL))));

        checks.add(new CheckMeta("fastplace", "快速放置检测", Material.BRICKS,
                List.of("&7检测高频放置方块"),
                List.of(knob("checks.fastplace.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.fastplace.min-interval-ms", "最小间隔", KnobType.LONG, 5, 20, 300, "ms"),
                        knob("checks.fastplace.streak", "连续次数", KnobType.INT, 1, 1, 10, "次"),
                        knob("checks.fastplace.max-per-second", "每秒最大数量", KnobType.INT, 1, 2, 30, "个"),
                        knob("checks.fastplace.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"),
                        knob("checks.fastplace.cancel", "取消放置事件", KnobType.BOOL))));

        checks.add(new CheckMeta("scaffold", "搭路视角检测", Material.SCAFFOLDING,
                List.of("&7检测仰头却在脚下连续放方块"),
                List.of(knob("checks.scaffold.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.scaffold.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"),
                        knob("checks.scaffold.cancel", "取消放置事件", KnobType.BOOL))));

        checks.add(new CheckMeta("commandspam", "命令刷屏检测", Material.COMMAND_BLOCK,
                List.of("&7检测短时间内刷命令"),
                List.of(knob("checks.commandspam.enabled", "启用检测", KnobType.BOOL),
                        knob("checks.commandspam.max-commands", "窗口内最大数量", KnobType.INT, 1, 2, 30, "条"),
                        knob("checks.commandspam.window-seconds", "统计窗口", KnobType.LONG, 1, 1, 15, "秒"),
                        knob("checks.commandspam.punish-vl", "处罚 VL", KnobType.INT, 1, 1, 50, "VL"),
                        knob("checks.commandspam.cancel", "取消命令", KnobType.BOOL))));

        addGrace("grace.join-ms", "进服宽限", 250, 0, 60000);
        addGrace("grace.teleport-ms", "传送宽限", 250, 0, 60000);
        addGrace("grace.world-change-ms", "跨世界宽限", 250, 0, 60000);
        addGrace("grace.portal-ms", "传送门宽限", 250, 0, 60000);
        addGrace("grace.respawn-ms", "重生宽限", 250, 0, 60000);
        addGrace("grace.velocity-ms", "击退/速度变化宽限", 250, 0, 60000);
        addGrace("grace.damage-ms", "受伤宽限", 100, 0, 30000);
        addGrace("grace.explosion-ms", "爆炸宽限", 250, 0, 30000);

        violationKnobs.put("decay", knob("violation.decay-seconds", "违规等级衰减时间", KnobType.INT, 10, 5, 600, "秒"));
        violationKnobs.put("cooldown", knob("violation.punish-cooldown-ms", "处罚冷却", KnobType.LONG, 500, 0, 60000, "ms"));
        violationKnobs.put("rapidban", knob("violation.use-rapidban", "使用 RapidBan 处罚", KnobType.BOOL));
        violationKnobs.put("alert-console", knob("alerts.to-console", "告警输出到控制台", KnobType.BOOL));
        violationKnobs.put("alert-log", knob("alerts.log-file", "写入日志文件", KnobType.BOOL));
        violationKnobs.put("alert-cooldown", knob("alerts.cooldown-ms", "同检查告警间隔", KnobType.LONG, 200, 200, 10000, "ms"));
    }

    private void addGrace(String path, String label, double step, double min, double max) {
        graceKnobs.put(path, knob(path, label, KnobType.LONG, step, min, max, "ms"));
    }

    private static Knob knob(String path, String label, KnobType type) {
        return new Knob(path, label, type, 1, 0, 1, "");
    }

    private static Knob knob(String path, String label, KnobType type, double step, double min, double max, String unit) {
        return new Knob(path, label, type, step, min, max, unit);
    }

    // ===================== 物品构建 =====================

    private ItemStack item(Material mat, String name, List<String> lore) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Settings.color(name));
            List<String> colored = new ArrayList<>();
            for (String l : lore) colored.add(Settings.color(l));
            meta.setLore(colored);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack pane() {
        return item(Material.GRAY_STAINED_GLASS_PANE, "&8", List.of());
    }

    private void fillBorder(SentryGui gui, int size) {
        for (int i = 0; i < size; i++) {
            if (gui.getInventory().getItem(i) == null) gui.set(i, pane(), null);
        }
    }

    // ===================== 打开页面 =====================

    public void openMain(Player p) {
        SentryGui gui = new SentryGui(SentryGui.Page.MAIN, null, 27, "&cSentryAC &8| &7主菜单");
        for (int i = 0; i < 27; i++) gui.set(i, pane(), null);

        gui.set(10, item(Material.COMPASS, "&c检测模块 &7(" + checks.size() + ")",
                List.of("&7开启/关闭各检查模块，", "&7点击进入可逐项调节阈值", "", "&e点击打开")),
                (pl, c) -> openChecks(pl));

        gui.set(12, item(Material.NAME_TAG, "&b插件适配",
                List.of("&7控制本服插件生态的适配开关", "&7未安装的插件会自动忽略", "", "&e点击打开")),
                (pl, c) -> openAdaptations(pl));

        gui.set(14, item(Material.CLOCK, "&e豁免与宽限",
                List.of("&7传送/击退/受伤/爆炸等合法行为", "&7给与的检测豁免时间", "", "&e点击打开")),
                (pl, c) -> openGrace(pl));

        gui.set(16, item(Material.DIAMOND_SWORD, "&c违规与处罚",
                List.of("&7违规衰减、处罚冷却、RapidBan、", "&7处罚命令与告警开关", "", "&e点击打开")),
                (pl, c) -> openPunish(pl));

        gui.set(20, item(Material.GRASS_BLOCK, "&a世界名单",
                List.of("&7点击切换世界是否", "&7完全禁用反作弊检测", "", "&e点击打开")),
                (pl, c) -> openWorlds(pl));

        gui.set(22, item(Material.BOOK, "&f运行状态",
                List.of("&7版本: &f" + plugin.getDescription().getVersion(),
                        "&7在线玩家: &f" + Bukkit.getOnlinePlayers().size(),
                        "&7累计违规: &f" + plugin.violations().totalFlags(),
                        "&7累计处罚: &f" + plugin.violations().totalPunishments(), "",
                        "&e点击在聊天栏输出完整状态")),
                (pl, c) -> {
                    pl.closeInventory();
                    pl.performCommand("sac status");
                });

        gui.set(24, item(Material.REDSTONE, "&c重载配置",
                List.of("&7重新读取 config.yml 并刷新插件适配", "", "&e点击执行重载")),
                (pl, c) -> {
                    plugin.reloadAll();
                    pl.sendMessage(Settings.color(plugin.settings().prefix + "&a配置与插件适配已重载。"));
                    openMain(pl);
                });

        gui.set(26, item(Material.BARRIER, "&c关闭", List.of("&7关闭界面")),
                (pl, c) -> pl.closeInventory());

        p.openInventory(gui.getInventory());
    }

    public void openChecks(Player p) {
        SentryGui gui = new SentryGui(SentryGui.Page.CHECKS, null, 45, "&cSentryAC &8| &7检测模块");
        for (int i = 0; i < 45; i++) gui.set(i, pane(), null);

        int slot = 10;
        for (CheckMeta meta : checks) {
            if (slot == 17) slot = 19;
            if (slot > 25) break;
            boolean enabled = plugin.getConfig().getBoolean("checks." + meta.key() + ".enabled", true);
            List<String> lore = new ArrayList<>(meta.desc());
            lore.add("");
            lore.add(enabled ? "&a状态: 已启用" : "&c状态: 已关闭");
            lore.add("&7处罚 VL: &f" + plugin.getConfig().getInt("checks." + meta.key() + ".punish-vl", 8));
            lore.add("");
            lore.add("&e左键 &7进入详细调节");
            lore.add("&e右键 &7快速开关");
            final int finalSlot = slot;
            Material icon = meta.icon();
            gui.set(slot++, item(enabled ? icon : Material.GRAY_DYE, (enabled ? "&a" : "&c") + meta.title(), lore),
                    (pl, c) -> {
                        if (c.isRightClick()) {
                            setBool("checks." + meta.key() + ".enabled", !enabled, pl);
                            openChecks(pl);
                        } else {
                            openCheckDetail(pl, meta.key());
                        }
                    });
        }

        gui.set(40, item(Material.ARROW, "&e返回主菜单", List.of("&7回到上一页")),
                (pl, c) -> openMain(pl));
        p.openInventory(gui.getInventory());
    }

    public void openCheckDetail(Player p, String key) {
        CheckMeta meta = findCheck(key);
        if (meta == null) {
            openChecks(p);
            return;
        }
        SentryGui gui = new SentryGui(SentryGui.Page.CHECK_DETAIL, key, 45, "&c检测: &f" + meta.title());
        for (int i = 0; i < 45; i++) gui.set(i, pane(), null);

        int slot = 10;
        for (Knob knob : meta.knobs()) {
            final int currentSlot = slot;
            gui.set(slot++, buildKnobItem(knob, key), (pl, c) -> {
                adjustKnob(pl, knob, c);
                openCheckDetail(pl, key);
            });
            if (slot > 34) break;
        }

        gui.set(40, item(Material.ARROW, "&e返回模块列表", List.of("&7回到上一页")),
                (pl, c) -> openChecks(pl));
        p.openInventory(gui.getInventory());
    }

    public void openAdaptations(Player p) {
        SentryGui gui = new SentryGui(SentryGui.Page.ADAPTATIONS, null, 45, "&cSentryAC &8| &b插件适配");
        for (int i = 0; i < 45; i++) gui.set(i, pane(), null);

        Map<String, String> descMap = new LinkedHashMap<>();
        for (AdaptationManager.Entry en : plugin.adaptations().entries()) {
            descMap.put(en.key, en.effect);
        }
        // 配置中存在的适配键（包含 ViaBackwards 等细分键）
        List<String> keys = new ArrayList<>(plugin.getConfig().getConfigurationSection("adaptations") != null
                ? plugin.getConfig().getConfigurationSection("adaptations").getKeys(false) : descMap.keySet());

        int slot = 9;
        for (String key : keys) {
            if (slot >= 35) break;
            boolean on = plugin.getConfig().getBoolean("adaptations." + key, true);
            String desc = descMap.getOrDefault(key, "控制该插件适配逻辑是否启用");
            if (key.equalsIgnoreCase("ViaBackwards")) desc = "ViaBackwards 跨版本兼容适配";
            List<String> lore = new ArrayList<>();
            lore.add("&7" + desc);
            lore.add("");
            lore.add(on ? "&a状态: 已开启" : "&c状态: 已关闭");
            lore.add("&7(仅在对应插件已安装时实际生效)");
            lore.add("");
            lore.add("&e左键 &7切换开关");
            gui.set(slot++, item(on ? Material.LIME_DYE : Material.GRAY_DYE, "&f" + key, lore),
                    (pl, c) -> {
                        setBool("adaptations." + key, !on, pl);
                        openAdaptations(pl);
                    });
        }

        gui.set(40, item(Material.ARROW, "&e返回主菜单", List.of("&7回到上一页")),
                (pl, c) -> openMain(pl));
        p.openInventory(gui.getInventory());
    }

    public void openGrace(Player p) {
        SentryGui gui = new SentryGui(SentryGui.Page.GRACE, null, 45, "&cSentryAC &8| &e豁免与宽限");
        for (int i = 0; i < 45; i++) gui.set(i, pane(), null);

        int slot = 9;
        for (Knob knob : graceKnobs.values()) {
            if (slot >= 35) break;
            gui.set(slot++, buildKnobItem(knob, null), (pl, c) -> {
                adjustKnob(pl, knob, c);
                openGrace(pl);
            });
        }
        gui.set(40, item(Material.ARROW, "&e返回主菜单", List.of("&7回到上一页")),
                (pl, c) -> openMain(pl));
        p.openInventory(gui.getInventory());
    }

    public void openPunish(Player p) {
        SentryGui gui = new SentryGui(SentryGui.Page.PUNISH, null, 45, "&cSentryAC &8| &c违规与处罚");
        for (int i = 0; i < 45; i++) gui.set(i, pane(), null);

        int slot = 9;
        for (Knob knob : violationKnobs.values()) {
            if (slot >= 35) break;
            gui.set(slot++, buildKnobItem(knob, null), (pl, c) -> {
                adjustKnob(pl, knob, c);
                openPunish(pl);
            });
        }

        List<String> cmds = plugin.getConfig().getStringList("violation.punish-commands");
        List<String> cmdLore = new ArrayList<>();
        cmdLore.add("&7按顺序以控制台执行，支持 &f{player} {check} {vl}");
        cmdLore.add("");
        if (cmds.isEmpty()) {
            cmdLore.add("&c(空，默认踢出)");
        } else {
            for (int i = 0; i < Math.min(cmds.size(), 6); i++) {
                cmdLore.add("&8" + (i + 1) + ". &f" + cmds.get(i));
            }
        }
        cmdLore.add("");
        cmdLore.add("&e使用命令编辑:");
        cmdLore.add("&7/sac punish add <命令>");
        cmdLore.add("&7/sac punish remove <序号>");
        gui.set(38, item(Material.PAPER, "&c处罚命令列表", cmdLore), null);

        gui.set(40, item(Material.ARROW, "&e返回主菜单", List.of("&7回到上一页")),
                (pl, c) -> openMain(pl));
        p.openInventory(gui.getInventory());
    }

    public void openWorlds(Player p) {
        SentryGui gui = new SentryGui(SentryGui.Page.WORLDS, null, 27, "&cSentryAC &8| &a世界名单");
        for (int i = 0; i < 27; i++) gui.set(i, pane(), null);

        List<String> blacklist = plugin.getConfig().getStringList("worlds.blacklist");
        int slot = 10;
        for (World w : Bukkit.getWorlds()) {
            if (slot >= 17) break;
            boolean blocked = blacklist.contains(w.getName().toLowerCase(Locale.ROOT));
            List<String> lore = new ArrayList<>();
            lore.add(blocked ? "&c状态: 该世界不进行任何检测" : "&a状态: 该世界正常检测");
            lore.add("");
            lore.add("&e左键 &7切换");
            gui.set(slot++, item(blocked ? Material.RED_CONCRETE : Material.GRASS_BLOCK, "&f" + w.getName(), lore),
                    (pl, c) -> {
                        List<String> list = new ArrayList<>(plugin.getConfig().getStringList("worlds.blacklist"));
                        String n = w.getName().toLowerCase(Locale.ROOT);
                        if (list.contains(n)) list.remove(n);
                        else list.add(n);
                        plugin.getConfig().set("worlds.blacklist", list);
                        plugin.applyConfigChange();
                        openWorlds(pl);
                    });
        }
        gui.set(22, item(Material.ARROW, "&e返回主菜单", List.of("&7回到上一页")),
                (pl, c) -> openMain(pl));
        p.openInventory(gui.getInventory());
    }

    // ===================== 参数编辑 =====================

    private ItemStack buildKnobItem(Knob knob, String checkKey) {
        FileConfiguration cfg = plugin.getConfig();
        String valueText;
        Material mat;
        if (knob.type() == KnobType.BOOL) {
            boolean v = cfg.getBoolean(knob.path(), true);
            valueText = v ? "&a开启" : "&c关闭";
            mat = v ? Material.LIME_DYE : Material.GRAY_DYE;
        } else {
            double v = cfg.getDouble(knob.path(), 0);
            valueText = "&e" + fmt.format(v) + (knob.unit().isEmpty() ? "" : " " + knob.unit());
            mat = Material.PAPER;
        }
        List<String> lore = new ArrayList<>();
        lore.add("&7配置项: &8" + knob.path());
        lore.add("&7当前值: " + valueText);
        lore.add("");
        if (knob.type() == KnobType.BOOL) {
            lore.add("&e左键 &7切换开关");
        } else {
            lore.add("&a左键 &7+" + fmt.format(knob.step()) + " " + knob.unit());
            lore.add("&c右键 &7-" + fmt.format(knob.step()) + " " + knob.unit());
            lore.add("&aShift+左键 &7+10 倍步长");
            lore.add("&cShift+右键 &7-10 倍步长");
            lore.add("&8范围: " + fmt.format(knob.min()) + " ~ " + fmt.format(knob.max()));
        }
        return item(mat, "&f" + knob.label(), lore);
    }

    private void adjustKnob(Player p, Knob knob, ClickType click) {
        FileConfiguration cfg = plugin.getConfig();
        if (knob.type() == KnobType.BOOL) {
            boolean current = cfg.getBoolean(knob.path(), true);
            cfg.set(knob.path(), !current);
            plugin.applyConfigChange();
            return;
        }
        boolean increase = click == ClickType.LEFT || click == ClickType.SHIFT_LEFT;
        boolean decrease = click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT;
        if (!increase && !decrease) return;
        int mult = (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) ? 10 : 1;

        double cur = cfg.getDouble(knob.path(), 0);
        double next = cur + (increase ? 1 : -1) * knob.step() * mult;
        next = Math.max(knob.min(), Math.min(knob.max(), next));
        next = Math.round(next * 1000.0) / 1000.0;

        switch (knob.type()) {
            case INT -> cfg.set(knob.path(), (int) Math.round(next));
            case LONG -> cfg.set(knob.path(), Math.round(next));
            case DOUBLE -> cfg.set(knob.path(), next);
            default -> { }
        }
        plugin.applyConfigChange();
    }

    private void setBool(String path, boolean value, Player p) {
        plugin.getConfig().set(path, value);
        plugin.applyConfigChange();
    }

    private CheckMeta findCheck(String key) {
        for (CheckMeta m : checks) {
            if (m.key().equalsIgnoreCase(key)) return m;
        }
        return null;
    }

    // ===================== 点击事件 =====================

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof SentryGui gui)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getInventory()) return;
        BiConsumer<Player, ClickType> action = gui.action(e.getRawSlot());
        if (action != null) {
            action.accept(p, e.getClick());
        }
    }
}
