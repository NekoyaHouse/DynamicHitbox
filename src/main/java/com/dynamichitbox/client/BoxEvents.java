package com.dynamichitbox.client;

import com.dynamichitbox.DynamicHitbox;
import com.dynamichitbox.manager.Boxes;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 客户端事件：离开/切世界清空同步态；世界渲染阶段绘制调试线框 */
@Mod.EventBusSubscriber(modid = DynamicHitbox.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class BoxEvents {
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut e) {
        Boxes.clearClient();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent e) {
        BoxDebug.render(e);
    }
}
