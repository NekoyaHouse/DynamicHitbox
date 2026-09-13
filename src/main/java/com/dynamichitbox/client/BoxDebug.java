package com.dynamichitbox.client;

import com.dynamichitbox.hitbox.BoxPart;
import com.dynamichitbox.hitbox.BoxState;
import com.dynamichitbox.manager.Boxes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/** 调试渲染：黄色=身体盒，青色=头部/部件盒；开关由服务端随同步包下发 */
public final class BoxDebug {
    private BoxDebug() {
    }

    public static void render(RenderLevelStageEvent e) {
        if (!Boxes.debug()) return;
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        PoseStack ps = e.getPoseStack();
        Vec3 cam = e.getCamera().getPosition();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);           // 世界坐标对齐相机
        MultiBufferSource.BufferSource src = mc.renderBuffers().bufferSource();
        VertexConsumer buf = src.getBuffer(RenderType.lines());

        for (Entity ent : mc.level.players()) {
            BoxState st = Boxes.stateOf(ent.getId());
            if (st == null || !st.active) continue;
            AABB body = st.at(ent.getX(), ent.getY(), ent.getZ());
            box(buf, ps, body, 1f, 1f, 0f);
            for (BoxPart p : st.parts) {
                AABB b = p.at(ent.getX(), ent.getY(), ent.getZ());
                box(buf, ps, b, 0f, 1f, 1f);
            }
        }
        src.endBatch();
        ps.popPose();
    }

    private static void box(VertexConsumer buf, PoseStack ps, AABB b, float r, float g, float bl) {
        LevelRenderer.renderLineBox(ps, buf, b, r, g, bl, 1f);
    }
}
