package dev.dhb;

import dev.dhb.pose.GaitNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkRegistry;

@Mod("dhb")
public final class Dhb {
    public Dhb() {
        String version = ModList.get().getModContainerById("dhb").orElseThrow().getModInfo().getVersion().toString();
        String protocol = version + "/gait1";
        GaitNetwork.register(NetworkRegistry.newSimpleChannel(ResourceLocation.fromNamespaceAndPath("dhb", "version"),
                () -> protocol, protocol::equals, protocol::equals));
    }
}
