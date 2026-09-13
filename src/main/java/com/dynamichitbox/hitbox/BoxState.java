package com.dynamichitbox.hitbox;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** 一次同步的碰撞箱状态：身体盒（自定义高度）+ 部件盒（头部） */
public class BoxState {
    public static final float BASE_W = 0.6f, BASE_H = 1.8f;     // 原版玩家宽高
    static final float HEAD_W = 0.6f, HEAD_H = 0.6f;            // 头部盒宽高
    static final float R = 0.3f, UP = 0.1f, LOW = 0.2f;         // 俯仰半径 / 平视上移 / 蹲下压低

    public int entityId;
    public boolean active;
    public float w = BASE_W, h = BASE_H;                        // 身体盒宽高

    public final List<BoxPart> parts = new ArrayList<>();

    /** 身体盒世界 AABB（锚定实体位置 = 原版盒底心） */
    public AABB at(double x, double y, double z) {
        return BoxUtil.box(x, y, z, w, h);
    }

    /** 受攻击判定盒 = 身体盒 ∪ 全部部件盒 */
    public AABB hitBox(double x, double y, double z) {
        AABB box = at(x, y, z);
        for (BoxPart p : parts) box = BoxUtil.union(box, p.at(x, y, z));
        return box;
    }

    /** 计算并附加头部盒，同时把身体盒高压到「姿态总高 − 头高 + UP」以与头部盒贴合 */
    public void head(Player p, boolean crouch, float fullH) {
        double yaw = Math.toRadians(p.getYRot()), pitch = Math.toRadians(p.getXRot());
        float low = crouch ? LOW : 0f;
        if (pitch < 0) low *= (float) (0.5 + 0.5 * Math.cos(pitch));   // 蹲下抬头：压低量渐减至半，头盒随之抬高
        double down = (R - low) * (1 - Math.cos(pitch));        // 俯仰下移：平视为最高点
        if (pitch < 0) down *= crouch ? 0 : 0.5;                // 抬头减半；蹲下抬头不再下移，避免偏低
        double dx = -Math.sin(yaw) * Math.sin(pitch) * R;       // 低头前移 / 抬头后移
        double dz = Math.cos(yaw) * Math.sin(pitch) * R;
        double[] cheat = BoxCheat.lateral(p, dx, dz);           // CheatAPI 横向偏移
        if (cheat != null) {
            dx += cheat[0];
            dz += cheat[1];
        }
        h = fullH - HEAD_H + UP;
        parts.add(new BoxPart(HEAD_W, HEAD_H, dx, fullH - HEAD_H - down + UP - low, dz));
    }

    /** 发送用副本（BoxPart 不可变，浅拷贝列表即可） */
    public BoxState copy() {
        BoxState s = new BoxState();
        s.entityId = entityId;
        s.active = active;
        s.w = w;
        s.h = h;
        s.parts.addAll(parts);
        return s;
    }
}
