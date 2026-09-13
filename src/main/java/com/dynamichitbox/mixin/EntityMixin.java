package com.dynamichitbox.mixin;

import com.dynamichitbox.hitbox.BoxState;
import com.dynamichitbox.manager.Boxes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 名字标签高度改绑到受攻击判定盒顶部，避免与头部盒重叠（原版 = bb 高 + 0.5） */
@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "getNameTagOffsetY", at = @At("HEAD"), cancellable = true)
    private void dhb$nameTagY(CallbackInfoReturnable<Float> cir) {
        Entity self = (Entity) (Object) this;
        BoxState st = Boxes.stateFor(self);
        if (st != null && st.active) {
            AABB box = st.hitBox(self.getX(), self.getY(), self.getZ());
            cir.setReturnValue((float) (box.maxY - box.minY + 0.5));
        }
    }
}
