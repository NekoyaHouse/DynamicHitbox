package dev.dhb.mixin;

import dev.dhb.selection.EntitySelection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerAttackMixin {
    @Inject(method = "attack(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void dhb$validateDirectAttack(Entity target, CallbackInfo callback) {
        ServerPlayer attacker = (ServerPlayer) (Object) this;
        if (target instanceof Player && !attacker.isSpectator() && !EntitySelection.canPickForAttack(attacker, target)) {
            callback.cancel();
        }
    }
}
