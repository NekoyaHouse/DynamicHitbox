package com.dynamichitbox.hitbox;

import net.minecraft.world.phys.AABB;

/** 碰撞箱部件：自身尺寸 + 相对父盒底心的偏移（dx=右, dy=上, dz=前） */
public final class BoxPart {
    public final float w, h;
    public final double dx, dy, dz;

    public BoxPart(float w, float h, double dx, double dy, double dz) {
        this.w = w;
        this.h = h;
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
    }

    /** 由父盒锚点生成世界盒 */
    public AABB at(double px, double py, double pz) {
        return BoxUtil.box(px + dx, py + dy, pz + dz, w, h);
    }
}
