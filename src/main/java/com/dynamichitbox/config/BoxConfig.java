package com.dynamichitbox.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Forge 配置：全部服务端权威（COMMON），改后自动生效 */
public final class BoxConfig {
    public static final ForgeConfigSpec COMMON_SPEC;

    public static final ForgeConfigSpec.BooleanValue ENABLE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_HEAD;
    public static final ForgeConfigSpec.IntValue SYNC_INTERVAL;
    public static final ForgeConfigSpec.BooleanValue DEBUG_RENDER;
    public static final ForgeConfigSpec.BooleanValue CHEAT;

    static {
        ForgeConfigSpec.Builder common = new ForgeConfigSpec.Builder();
        ENABLE = common.comment("总开关").define("enable", true);
        ENABLE_HEAD = common.comment("动态头部碰撞箱：头部盒跟随视角移动")
                .define("enableHead", true);
        SYNC_INTERVAL = common.comment("服务端→客户端同步间隔（tick）")
                .defineInRange("syncIntervalTicks", 1, 1, 100);
        DEBUG_RENDER = common.comment("在客户端绘制碰撞箱线框（随同步包下发）")
                .define("debugRenderHitbox", false);
        CHEAT = common.comment("启用 CheatAPI 头部横向偏移组件")
                .define("cheatApi", true);
        COMMON_SPEC = common.build();
    }

    private BoxConfig() {
    }
}
