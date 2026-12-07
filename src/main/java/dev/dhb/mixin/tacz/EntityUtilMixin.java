package dev.dhb.mixin.tacz;

import com.tacz.guns.entity.EntityKineticBullet.EntityResult;
import dev.dhb.compat.tacz.CorrectedPlayers;
import dev.dhb.geometry.Hit;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.tacz.guns.util.EntityUtil", remap = false)
abstract class EntityUtilMixin {
    @Redirect(method = {"findEntityOnPath", "findEntitiesOnPath"}, require = 2,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static List<Entity> dhb$candidates(Level level, Entity source, AABB bounds, Predicate<Entity> filter,
                                                Projectile bullet, Vec3 start, Vec3 end) {
        return CorrectedPlayers.candidates(level, source, bounds, filter, bullet, start, end);
    }

    @Inject(method = "getHitResult(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lcom/tacz/guns/entity/EntityKineticBullet$EntityResult;",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/util/HitboxHelper;getFixedBoundingBox(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/AABB;"),
            cancellable = true)
    private static void dhb$clipPlayer(Projectile projectile, Entity target, Vec3 start, Vec3 end,
                                       CallbackInfoReturnable<EntityResult> callback) {
        if (!(target instanceof Player player)) {
            return;
        }

        Hit hit = CorrectedPlayers.clip(player, projectile.getOwner(), start, end);
        callback.setReturnValue(hit == null ? null : new EntityResult(player, hit.getPoint(), hit.getHead()));
    }
}
