package dev.dhb.mixin;

import dev.dhb.lag.NativeHistory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerPlayerTeleportMixin {
    @Shadow public ServerPlayer player;

    // Both same-world teleport overloads converge here, including commands, pearls and movement corrections.
    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("HEAD"))
    private void dhb$discardPoseHistory(CallbackInfo callback) {
        NativeHistory.invalidate(player);
    }
}
