package com.sentryac;

import org.bukkit.Location;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 每名在线玩家的运行期检测数据。
 */
public final class PlayerProfile {

    public final UUID uuid;
    public final String name;

    /** 全局豁免截止时间（System.nanoTime 基准，下同） */
    public long graceUntil;

    /** /sac exempt 手动豁免截止时间 */
    public long manualExemptUntil;

    /** 每个检查最近一次告警时间，用于限流 */
    public final Map<String, Long> lastAlertAt = new HashMap<>();
    /** 每个检查的当前违规等级 */
    public final Map<String, Integer> vl = new HashMap<>();
    /** 每个检查最近一次违规时间，用于衰减 */
    public final Map<String, Long> lastFlagAt = new HashMap<>();
    /** 处罚冷却截止 */
    public long punishCooldownUntil;

    // ---- 移动 ----
    public long lastMoveNano;
    public Location lastSafe;
    public int airTicks;
    public int ascentTicks;
    public double speedDist;
    public long speedTimeNano;
    /** 水面行走统计 */
    public double waterDist;
    public long waterTimeNano;
    public int waterSurfaceTicks;

    // ---- 摔落 ----
    public double fallDistance;
    public boolean tookFallDamage;
    public boolean pendingFallCheck;

    // ---- 战斗 ----
    /** 最近攻击过的目标 UUID -> 时间 */
    public final Map<UUID, Long> recentTargets = new HashMap<>();
    /** 挥臂时间戳（点击间隔样本） */
    public final Deque<Long> swingTimes = new ArrayDeque<>();

    // ---- 方块 ----
    public long lastBreakNano;
    public long lastBlockInteractNano;
    public int breakStreak;
    public long lastPlaceNano;
    public int placeStreak;
    public final Deque<Long> placeTimes = new ArrayDeque<>();
    public final Deque<Long> scaffoldTimes = new ArrayDeque<>();

    // ---- 命令 ----
    public final Deque<Long> commandTimes = new ArrayDeque<>();

    // ---- 状态 ----
    public boolean verbose;
    public boolean alertsDisabled;
    /** 插件主动回拉时置位，避免触发传送豁免 */
    public boolean suppressTeleportGrace;
    public long lastSetbackNano;

    public PlayerProfile(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }

    public void resetMovement() {
        airTicks = 0;
        ascentTicks = 0;
        speedDist = 0;
        speedTimeNano = 0;
        waterDist = 0;
        waterTimeNano = 0;
        waterSurfaceTicks = 0;
    }

    public void resetFall() {
        fallDistance = 0;
        tookFallDamage = false;
        pendingFallCheck = false;
    }

    public static void pruneDeque(Deque<Long> deque, long cutoff) {
        while (!deque.isEmpty() && deque.peekFirst() < cutoff) {
            deque.pollFirst();
        }
    }

}
