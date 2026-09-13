package com.dynamichitbox.mixin;

import com.dynamichitbox.manager.Boxes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * TaCZ 适配（可选依赖）：TaCZ 与其 InstantHit 追加模组都用自有射线检测，
 * 取盒统一经过 HitboxHelper，故在此把其中的 getBoundingBox 换成模组盒；
 * 延迟补偿缓存同样写入模组盒，避免其覆盖。未安装 TaCZ 时（@Pseudo）本 mixin 自动跳过。
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.util.HitboxHelper")
public class TaczMixin {
    @Redirect(method = "getFixedBoundingBox", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB dhb$fixed(Entity e) {
        return Boxes.hitBox(e);
    }

    @Redirect(method = "onPlayerTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB dhb$tick(Player p) {
        return Boxes.hitBox(p);
    }

    @Redirect(method = "getBoundingBox", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB dhb$cache(Player p) {
        return Boxes.hitBox(p);
    }
}
