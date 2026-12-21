package com.sentryac;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 负责识别服务器插件生态，并为各插件提供针对性的反作弊适配（豁免/阈值放宽）。
 * 所有第三方 API 均通过反射调用并以 try/catch 兜底，插件缺失或版本变化不会导致主程序出错。
 */
public final class AdaptationManager {

    public static final class Entry {
        public final String key;
        public final String plugins;   // 展示名
        public final boolean installed;
        public final boolean enabled;
        public final String effect;

        Entry(String key, String plugins, boolean installed, boolean enabled, String effect) {
            this.key = key;
            this.plugins = plugins;
            this.installed = installed;
            this.enabled = enabled;
            this.effect = effect;
        }
    }

    private final SentryAC plugin;
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    private boolean auraSkills, gsit, veinMiner, worldEdit, dominion, orbital, weaponMaker;
    private boolean viaVersion, viaBackwards, protocolLib, authMe, controlPlayer;
    private boolean multiverse, simpleRtp, quickShop, shopkeepers, rapidBan;

    // 反射缓存
    private Method weGetSession;
    private boolean weLooked;
    private Method authMeIsAuthenticated;
    private Method viaGetPlayerVersion;
    private boolean viaLooked;
    private int serverProtocol = -1;

    public AdaptationManager(SentryAC plugin) {
        this.plugin = plugin;
        refresh();
    }

    private boolean cfgOn(String key) {
        return plugin.settings().adaptationEnabled(key);
    }

    public void refresh() {
        entries.clear();

        auraSkills = cfgOn("AuraSkills") && installed("AuraSkills");
        gsit = cfgOn("GSit") && installed("GSit");
        veinMiner = cfgOn("VeinMiner") && installed("VeinMiner", "veinminer");
        worldEdit = cfgOn("WorldEdit") && installed("WorldEdit", "FastAsyncWorldEdit");
        dominion = cfgOn("Dominion") && installed("Dominion");
        orbital = cfgOn("OrbitalStrike") && installed("OrbitalStrikeCannon", "orbitalstrike", "OrbitalStrike");
        weaponMaker = cfgOn("WeaponMaker") && installed("WeaponMaker");
        viaVersion = cfgOn("ViaVersion") && installed("ViaVersion");
        viaBackwards = cfgOn("ViaBackwards") && installed("ViaBackwards");
        protocolLib = cfgOn("ProtocolLib") && installed("ProtocolLib");
        authMe = cfgOn("AuthMe") && installed("AuthMe");
        controlPlayer = cfgOn("ControlPlayer") && installed("ControlPlayer");
        multiverse = cfgOn("Multiverse") && installed("Multiverse-Core");
        simpleRtp = cfgOn("SimpleRTP") && installed("SimpleRTP");
        quickShop = cfgOn("QuickShop") && installed("QuickShop-Hikari", "QuickShop");
        shopkeepers = cfgOn("Shopkeepers") && installed("Shopkeepers");
        rapidBan = installed("RapidBan");

        // 反射句柄失效重建
        weLooked = false;
        weGetSession = null;
        authMeIsAuthenticated = null;
        viaLooked = false;
        viaGetPlayerVersion = null;

        add("AuraSkills", "AuraSkills", installed("AuraSkills"), auraSkills,
                "二段跳/冲刺/传送给移动豁免；速度阈值 x1.3；滞空判定 +6 tick");
        add("GSit", "GSit", installed("GSit"), gsit,
                "坐下/躺下（骑乘载具或非水中游泳姿态）时跳过移动检测");
        add("VeinMiner", "VeinMiner", installed("VeinMiner", "veinminer"), veinMiner,
                "同 tick 连锁破坏砖块豁免，并将方块检测宽限 800ms");
        add("WorldEdit", "WorldEdit / FAWE", installed("WorldEdit", "FastAsyncWorldEdit"), worldEdit,
                "存在 WorldEdit 编辑会话（或 worldedit.* 权限）时跳过方块检测");
        add("Dominion", "Dominion", installed("Dominion"), dominion,
                "传送/速度变化给 2s 移动豁免（领地传送/保护取消伤害等）");
        add("OrbitalStrike", "OrbitalStrikeCannon / orbitalstrike", installed("OrbitalStrikeCannon", "orbitalstrike", "OrbitalStrike"), orbital,
                "爆炸/轨道打击击飞给 4s 移动豁免");
        add("WeaponMaker", "WeaponMaker", installed("WeaponMaker"), weaponMaker,
                "近战攻击距离阈值 +1.5 格；自定义武器不触发原版挥臂异常");
        add("ViaVersion", "ViaVersion / ViaBackwards", installed("ViaVersion", "ViaBackwards"), viaVersion || viaBackwards,
                "非原生协议客户端：移动阈值 x1.3、距离 +0.5 格、关闭依赖原版视角的检测");
        add("AuthMe", "AuthMe", installed("AuthMe"), authMe,
                "未登录玩家不参与任何检测");
        add("ControlPlayer", "ControlPlayer", installed("ControlPlayer"), controlPlayer,
                "被控制玩家（sentryac.exempt 权限或 controlplayer 元数据）免检，支持 /sac exempt");
        add("Multiverse", "Multiverse-Core", installed("Multiverse-Core"), multiverse,
                "跨世界传送给 3s 移动豁免并重置检测状态");
        add("SimpleRTP", "SimpleRTP", installed("SimpleRTP"), simpleRtp,
                "随机传送后给 2.5s 移动豁免");
        add("QuickShop", "QuickShop-Hikari / QuickShop", installed("QuickShop-Hikari", "QuickShop"), quickShop,
                "商店交互不触发攻击/物品检测");
        add("Shopkeepers", "Shopkeepers", installed("Shopkeepers"), shopkeepers,
                "无视商店 NPC（NPC 元数据实体）的伤害距离判定");
        add("ProtocolLib", "ProtocolLib", installed("ProtocolLib"), protocolLib,
                "兼容共存，无需依赖（若后续启用数据包级检测会自动接管）");
        add("OtherPlugins", "RapidBan / LuckPerms / Vault / PlaceholderAPI / XConomy / 等", true, true,
                "权限走标准 Bukkit 接口；处罚可配置调用 RapidBan；经济/菜单/聊天/皮肤类插件不影响检测");
    }

    private void add(String key, String name, boolean installed, boolean enabled, String effect) {
        entries.put(key, new Entry(key, name, installed, enabled, effect));
    }

    public java.util.Collection<Entry> entries() {
        return entries.values();
    }

    public boolean has(String key) {
        Entry e = entries.get(key);
        return e != null && e.enabled;
    }

    private boolean installed(String... aliases) {
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            if (!p.isEnabled()) continue;
            String n = p.getName().toLowerCase(Locale.ROOT);
            for (String a : aliases) {
                if (n.equals(a.toLowerCase(Locale.ROOT))) return true;
            }
        }
        return false;
    }

    // ===================== 适配效果 =====================

    public boolean auraSkills() { return auraSkills; }
    public boolean orbital() { return orbital; }
    public boolean weaponMaker() { return weaponMaker; }
    public boolean veinMiner() { return veinMiner; }
    public boolean worldEdit() { return worldEdit; }
    public boolean viaActive() { return viaVersion || viaBackwards; }
    public boolean authMe() { return authMe; }
    public boolean controlPlayer() { return controlPlayer; }
    public boolean rapidBan() { return rapidBan; }
    public boolean shopkeepers() { return shopkeepers; }

    /** 速度阈值倍率（技能/跨版本客户端） */
    public double speedMultiplier(Player p) {
        double mult = 1.0;
        if (auraSkills) mult *= 1.30;
        if (viaActive() && isLegacyClient(p)) mult *= 1.30;
        return mult;
    }

    /** 滞空判定额外宽限 tick */
    public int flyAirBonus(Player p) {
        int bonus = 0;
        if (auraSkills) bonus += 6;
        if (viaActive() && isLegacyClient(p)) bonus += 4;
        return bonus;
    }

    /** 近战攻击距离额外容差 */
    public double reachBonus(Player p) {
        double bonus = 0;
        if (weaponMaker) bonus += 1.5;
        if (viaActive() && isLegacyClient(p)) bonus += 0.5;
        return bonus;
    }

    public boolean isShopkeeperNpc(Entity entity) {
        if (!shopkeepers) return false;
        try {
            return entity.hasMetadata("NPC") || entity.hasMetadata("shopkeeper") || entity.hasMetadata("Shopkeeper");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** GSit / 骑乘 / 躺下姿态：移动检测豁免 */
    public boolean isSitting(Player p) {
        if (p.isInsideVehicle()) return true;
        if (gsit) {
            return p.getPose() == org.bukkit.entity.Pose.SWIMMING
                    && !p.isInWater()
                    && !p.isSwimming()
                    && !p.isRiptiding()
                    && !p.isGliding();
        }
        return false;
    }

    /** WorldEdit 编辑会话激活中（方块检测豁免） */
    public boolean hasWorldEditSession(Player p) {
        if (!worldEdit) return false;
        try {
            if (!weLooked) {
                weLooked = true;
                Plugin we = Bukkit.getPluginManager().getPlugin("WorldEdit");
                if (we != null) {
                    try {
                        weGetSession = we.getClass().getMethod("getSession", Player.class);
                    } catch (NoSuchMethodException e) {
                        weGetSession = null;
                    }
                }
            }
            if (weGetSession != null) {
                Plugin we = Bukkit.getPluginManager().getPlugin("WorldEdit");
                if (we != null) {
                    Object session = weGetSession.invoke(we, p);
                    return session != null;
                }
            }
        } catch (Throwable ignored) {
            // 反射失败则退化为权限判断
        }
        return p.hasPermission("worldedit.*") || p.hasPermission("worldedit.session");
    }

    /** AuthMe：未登录玩家返回 true（应跳过检测） */
    public boolean isUnauthenticated(Player p) {
        if (!authMe) return false;
        try {
            if (authMeIsAuthenticated == null) {
                Class<?> api = Class.forName("fr.xephi.authme.api.v3.AuthMeApi");
                Object instance = api.getMethod("getInstance").invoke(null);
                authMeIsAuthenticated = api.getMethod("isAuthenticated", Player.class);
                return !(Boolean) authMeIsAuthenticated.invoke(instance, p);
            }
            Class<?> api = Class.forName("fr.xephi.authme.api.v3.AuthMeApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            return !(Boolean) authMeIsAuthenticated.invoke(instance, p);
        } catch (Throwable ignored) {
            // API 不可用时退化为：登录插件通常限制未登录移动，这里不做豁免以免漏检
            return false;
        }
    }

    /** 被 ControlPlayer 之类插件接管的玩家 */
    public boolean isUnderControl(Player p) {
        if (!controlPlayer) return false;
        try {
            return p.hasMetadata("controlplayer") || p.hasMetadata("controlled") || p.hasPermission("controlplayer.controlled");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** ViaVersion：客户端协议与服务器原生协议不同则视为跨版本客户端 */
    public boolean isLegacyClient(Player p) {
        if (!viaActive()) return false;
        try {
            if (!viaLooked) {
                viaLooked = true;
                Class<?> via = Class.forName("com.viaversion.viaversion.api.Via");
                Object api = via.getMethod("getAPI").invoke(null);
                Class<?> apiCls = Class.forName("com.viaversion.viaversion.api.ViaAPI");
                viaGetPlayerVersion = apiCls.getMethod("getPlayerVersion", UUID.class);
                try {
                    serverProtocol = Bukkit.getUnsafe().getProtocolVersion();
                } catch (Throwable t) {
                    serverProtocol = -1;
                }
                if (api == null) viaGetPlayerVersion = null;
            }
            if (viaGetPlayerVersion == null) return false;
            Class<?> via = Class.forName("com.viaversion.viaversion.api.Via");
            Object api = via.getMethod("getAPI").invoke(null);
            int clientProtocol = (int) viaGetPlayerVersion.invoke(api, p.getUniqueId());
            return serverProtocol > 0 && clientProtocol != serverProtocol;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 未登录/被控制等全局性检测豁免 */
    public boolean isGloballyExempt(Player p) {
        if (authMe && isUnauthenticated(p)) return true;
        if (controlPlayer && isUnderControl(p)) return true;
        return false;
    }

    /** 玩家是否处于无法被原版机制解释的状态（药水等），供移动检测使用 */
    public boolean hasMovementPotion(Player p) {
        return p.hasPotionEffect(PotionEffectType.LEVITATION)
                || p.hasPotionEffect(PotionEffectType.SLOW_FALLING)
                || p.hasPotionEffect(PotionEffectType.JUMP_BOOST);
    }

    public static List<String> installedPluginNames() {
        List<String> list = new ArrayList<>();
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            list.add(p.getName() + (p.isEnabled() ? "" : "(disabled)"));
        }
        return list;
    }
}
