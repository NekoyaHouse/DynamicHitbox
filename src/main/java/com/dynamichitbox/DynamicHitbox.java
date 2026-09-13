package com.dynamichitbox;

import com.dynamichitbox.client.BoxClient;
import com.dynamichitbox.config.BoxConfig;
import com.dynamichitbox.manager.Boxes;
import com.dynamichitbox.network.BoxNet;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 主入口（客户端/服务端同 jar，双端必须同时安装） */
@Mod(DynamicHitbox.MOD_ID)
public class DynamicHitbox {
    public static final String MOD_ID = "dynamichitbox";
    public static final Logger LOGGER = LoggerFactory.getLogger(DynamicHitbox.class);

    public DynamicHitbox() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        bus.addListener(this::commonSetup);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, BoxConfig.COMMON_SPEC);
        if (FMLEnvironment.dist == Dist.CLIENT) BoxClient.register();
        MinecraftForge.EVENT_BUS.register(Boxes.class);
    }

    private void commonSetup(FMLCommonSetupEvent ev) {
        ev.enqueueWork(BoxNet::register);
        LOGGER.info("DynamicHitbox initialized");
    }
}
