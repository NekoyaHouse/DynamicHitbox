package com.dynamichitbox.client;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

/** 客户端专用注册：服务端永远不会加载本类 */
public final class BoxClient {
    private BoxClient() {
    }

    /** 在原版模组列表挂上"配置"按钮 */
    public static void register() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, screen) -> new BoxConfigScreen(screen)));
    }
}
