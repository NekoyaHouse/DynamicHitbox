package com.dynamichitbox.hitbox;

import net.minecraft.world.phys.AABB;

/** AABB 工具 */
public final class BoxUtil {
    private BoxUtil() {
    }

    /** 以中心生成宽 w 高 h 的轴对齐盒（底面在 y） */
    public static AABB box(double x, double y, double z, float w, float h) {
        double r = w / 2.0;
        return new AABB(x - r, y, z - r, x + r, y + h, z + r);
    }

    /** 两盒并集（仍为轴对齐） */
    public static AABB union(AABB a, AABB b) {
        return new AABB(Math.min(a.minX, b.minX), Math.min(a.minY, b.minY), Math.min(a.minZ, b.minZ),
                Math.max(a.maxX, b.maxX), Math.max(a.maxY, b.maxY), Math.max(a.maxZ, b.maxZ));
    }
}
