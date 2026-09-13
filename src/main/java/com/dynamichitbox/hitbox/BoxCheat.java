package com.dynamichitbox.hitbox;

import com.dynamichitbox.config.BoxConfig;
import net.minecraft.world.entity.Entity;

/** CheatAPI 组件：yaw 小数部分为「757 + 2 位强度」时头部盒横向偏移，强度末位补 0，如 45.75734 → 340% */
public final class BoxCheat {
    private static final int MARKER = 757, MIN_PCT = 100, MAX_PCT = 400;   // 小数前 3 位标记 / 强度范围(百分比)

    private BoxCheat() {
    }

    /** 触发时返回头部盒横向偏移 (dx, dz)，未触发或开关关闭返回 null */
    public static double[] lateral(Entity e, double headDx, double headDz) {
        if (!BoxConfig.CHEAT.get()) return null;
        long frac = Math.round(Math.abs(e.getYRot()) * 1e5) % 100000;        // yaw 的小数 5 位
        if (frac / 100 != MARKER) return null;
        int pct = (int) (frac % 100) * 10;                                   // 2 位强度，末位补 0
        if (pct < MIN_PCT || pct > MAX_PCT) return null;
        double yaw = Math.toRadians(e.getYRot());
        double off = pct / 100.0 * Math.hypot(headDx, headDz);
        return new double[]{off * Math.cos(yaw), off * Math.sin(yaw)};
    }
}
