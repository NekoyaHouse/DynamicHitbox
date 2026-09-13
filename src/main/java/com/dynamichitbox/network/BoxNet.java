package com.dynamichitbox.network;

import com.dynamichitbox.DynamicHitbox;
import com.dynamichitbox.manager.Boxes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** 网络通道：注册与收发（仅 S2C 同步包） */
public class BoxNet {
    public static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(DynamicHitbox.MOD_ID, "main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private static int id;

    public static void register() {
        CHANNEL.registerMessage(id++, BoxPacket.class, BoxPacket::encode,
                BoxPacket::decode, BoxNet::handleSync);
    }

    public static void send(BoxPacket pkt, ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), pkt);
    }

    private static void handleSync(BoxPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_CLIENT)
                Boxes.applySync(pkt);
        });
        ctx.get().setPacketHandled(true);
    }
}
