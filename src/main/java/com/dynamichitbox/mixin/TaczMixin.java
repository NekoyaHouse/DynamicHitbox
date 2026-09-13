package com.dynamichitbox.mixin;

import com.dynamichitbox.manager.Boxes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * TaCZ 适配（可选依赖）：TaCZ 本体与其 InstantHit 追加模组的子弹判定统一取盒于
 * HitboxHelper.getFixedBoundingBox（TaCZ 的 EntityUtil.getHitResult、
 * InstantHit 的 instanthit$onBulletTick 内联判定均调它），故在此直接接管该方法，
 * 使两者一律按模组盒判定，并跳过 TaCZ 自身的膨胀、偏移与延迟补偿缓存。
 * 未安装 TaCZ 时（@Pseudo）本 mixin 自动跳过。
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.util.HitboxHelper")
public class TaczMixin {
    @Inject(method = "getFixedBoundingBox", at = @At("HEAD"), cancellable = true)
    private static void dhb$bulletBox(Entity entity, Entity owner, CallbackInfoReturnable<AABB> cir) {
        cir.setReturnValue(Boxes.hitBox(entity));
    }
}
