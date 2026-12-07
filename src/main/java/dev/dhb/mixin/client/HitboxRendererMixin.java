package dev.dhb.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dhb.geometry.Hitboxes;
import dev.dhb.geometry.PartBox;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EntityRenderDispatcher.class)
abstract class HitboxRendererMixin {
    @Redirect(method = "renderHitbox", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLineBox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/phys/AABB;FFFF)V"))
    private static void dhb$draw(PoseStack stack, VertexConsumer lines, AABB original,
                                 float r, float g, float b, float a, PoseStack parent, VertexConsumer buffer,
                                 Entity entity, float partialTick) {
        if (!(entity instanceof Player player)) {
            LevelRenderer.renderLineBox(stack, lines, original, r, g, b, a);
            return;
        }
        // The dispatcher has removed the render offset, but its origin is still interpolated.
        // Picking anchors the same part frames at the player's current tick position.
        stack.pushPose();
        stack.translate(player.getX() - Mth.lerp(partialTick, player.xOld, player.getX()),
                player.getY() - Mth.lerp(partialTick, player.yOld, player.getY()),
                player.getZ() - Mth.lerp(partialTick, player.zOld, player.getZ()));
        for (PartBox box : Hitboxes.boxes(player)) {
            stack.pushPose();
            Matrix4f frame = new Matrix4f(box.getFrame());
            stack.mulPoseMatrix(frame);
            stack.last().normal().mul(new Matrix3f().set(frame));
            LevelRenderer.renderLineBox(stack, lines, -box.getHalfX(), -box.getHalfY(), -box.getHalfZ(),
                    box.getHalfX(), box.getHalfY(), box.getHalfZ(), r, g, b, a);
            stack.popPose();
        }
        stack.popPose();
    }
}
