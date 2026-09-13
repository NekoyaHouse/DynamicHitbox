package com.dynamichitbox.manager;

import com.dynamichitbox.config.BoxConfig;
import com.dynamichitbox.hitbox.BoxState;
import com.dynamichitbox.network.BoxNet;
import com.dynamichitbox.network.BoxPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 碰撞箱管理器：服务端权威计算 + 节流同步；客户端存放同步态 */
public final class Boxes {
    /** 服务端每玩家缓存，输入无变化时整帧跳过 */
    private static final class Srv {
        final BoxState cur = new BoxState();
        Pose pose;
        float yaw = Float.NaN, pitch = Float.NaN;
        boolean head, debug, pending;
        int sent = Integer.MIN_VALUE;
    }

    private static final Map<UUID, Srv> SRV = new HashMap<>();          // 服务端：玩家 UUID
    private static final Map<Integer, BoxState> CLI = new HashMap<>();  // 客户端：实体 id

    private static int tick;
    private static boolean debug;

    private Boxes() {
    }

    /** 服务端每 tick：输入有变才重算，按间隔节流发送 */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        tick++;
        int interval = BoxConfig.SYNC_INTERVAL.get();
        boolean head = BoxConfig.ENABLE.get() && BoxConfig.ENABLE_HEAD.get();
        boolean dbg = BoxConfig.DEBUG_RENDER.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Srv c = SRV.computeIfAbsent(p.getUUID(), k -> new Srv());
            Pose pose = p.getPose();
            float yaw = p.getYRot(), pitch = p.getXRot();
            if (pose != c.pose || yaw != c.yaw || pitch != c.pitch || head != c.head || dbg != c.debug) {
                c.pose = pose;
                c.yaw = yaw;
                c.pitch = pitch;
                c.head = head;
                c.debug = dbg;
                compute(p, c.cur, head);
                c.pending = true;
            }
            // sent 为 MIN_VALUE 表示从未发送（直接相减会 int 溢出，故单独判断）
            if (c.pending && (c.sent == Integer.MIN_VALUE || tick - c.sent >= interval)) {
                BoxPacket pkt = new BoxPacket(c.cur.copy(), dbg);
                for (ServerPlayer r : server.getPlayerList().getPlayers())
                    if (r.level().dimension() == p.level().dimension()) BoxNet.send(pkt, r);
                c.sent = tick;
                c.pending = false;
            }
        }
    }

    /** 玩家离开时清理缓存 */
    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent e) {
        SRV.remove(e.getEntity().getUUID());
    }

    /** 加入时补发同维度已有玩家的当前状态 */
    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) snapshot(p);
    }

    /** 换维度时同理补发 */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) snapshot(p);
    }

    /** 静止玩家的状态不会变化、永不重发，故新到的客户端需主动补一份 */
    private static void snapshot(ServerPlayer p) {
        boolean dbg = BoxConfig.DEBUG_RENDER.get();
        for (ServerPlayer r : p.getServer().getPlayerList().getPlayers()) {
            if (r == p || r.level().dimension() != p.level().dimension()) continue;
            Srv c = SRV.get(r.getUUID());
            if (c != null && c.cur.active) BoxNet.send(new BoxPacket(c.cur.copy(), dbg), p);
        }
    }

    /** 原地重算：身体盒取自定义高度；头部开启时在站立/蹲下姿态附加头部盒 */
    private static void compute(ServerPlayer p, BoxState s, boolean head) {
        s.entityId = p.getId();
        s.parts.clear();
        if (!BoxConfig.ENABLE.get()) {
            s.active = false;
            return;
        }
        Pose pose = p.getPose();
        EntityDimensions d = p.getDimensions(pose);
        s.w = d.width;
        s.h = d.height;
        s.active = true;
        if (head && (pose == Pose.STANDING || pose == Pose.CROUCHING))
            s.head(p, pose == Pose.CROUCHING, d.height);
    }

    /** S2C：应用同步态，并取走 debug 渲染标志 */
    public static void applySync(BoxPacket pkt) {
        debug = pkt.debug;
        BoxState s = pkt.state;
        if (s.active) CLI.put(s.entityId, s);
        else CLI.remove(s.entityId);
    }

    /** 客户端 debug 渲染标志（无同步数据时为 false） */
    public static boolean debug() {
        return debug;
    }

    /** 客户端离开/切世界时清空，避免 entityId 复用串扰 */
    public static void clearClient() {
        CLI.clear();
        debug = false;
    }

    public static BoxState stateOf(int entityId) {
        return CLI.get(entityId);
    }

    /** 按所在端取状态：客户端按实体 id，服务端按 UUID */
    public static BoxState stateFor(Entity e) {
        if (e.level().isClientSide) return CLI.get(e.getId());
        Srv c = SRV.get(e.getUUID());
        return c == null ? null : c.cur;
    }

    /** 受攻击判定盒：命中激活态返回模组盒，否则回退原版 bb */
    public static AABB hitBox(Entity e) {
        BoxState st = stateFor(e);
        return st != null && st.active ? st.hitBox(e.getX(), e.getY(), e.getZ()) : e.getBoundingBox();
    }
}
