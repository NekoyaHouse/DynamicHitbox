package dev.dhb.mixin;

import dev.dhb.selection.EntitySelection;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ProjectileUtil.class)
abstract class ProjectileUtilMixin {
    @Inject(method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At("HEAD"), cancellable = true)
    private static void dhb$pick(Entity source, Vec3 start, Vec3 end, AABB bounds, Predicate<Entity> filter,
                                 double distanceSquared, CallbackInfoReturnable<EntityHitResult> callback) {
        callback.setReturnValue(EntitySelection.pick(source, start, end, bounds, filter, distanceSquared));
    }

    @Inject(method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At("HEAD"), cancellable = true)
    private static void dhb$projectile(Level level, Entity source, Vec3 start, Vec3 end, AABB bounds,
                                       Predicate<Entity> filter, float margin, CallbackInfoReturnable<EntityHitResult> callback) {
        callback.setReturnValue(EntitySelection.projectile(level, source, start, end, bounds, filter, margin));
    }
}
