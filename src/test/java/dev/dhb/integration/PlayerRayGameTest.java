package dev.dhb.integration;

import com.mojang.authlib.GameProfile;
import dev.dhb.geometry.Hit;
import dev.dhb.geometry.Hitboxes;
import dev.dhb.selection.EntitySelection;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.NetworkRegistry;
import org.joml.Matrix4d;

@GameTestHolder("dhb")
@PrefixGameTestTemplate(false)
public class PlayerRayGameTest {
    @GameTest(template = "empty")
    public static void channelVersions(GameTestHelper test) throws ReflectiveOperationException {
        ResourceLocation channel = new ResourceLocation("dhb", "version");
        String version = ModList.get().getModContainerById("dhb").orElseThrow().getModInfo().getVersion().toString();
        Method advertisedVersions = NetworkRegistry.class.getDeclaredMethod("buildChannelVersions");
        advertisedVersions.setAccessible(true);
        Map<?, ?> advertised = (Map<?, ?>) advertisedVersions.invoke(null);
        String protocol = version + "/gait1";
        test.assertTrue(protocol.equals(advertised.get(channel)), "unexpected advertised protocol: " + advertised.get(channel));
        for (String name : new String[]{"validateClientChannels", "validateServerChannels"}) {
            Method validate = NetworkRegistry.class.getDeclaredMethod(name, Map.class);
            validate.setAccessible(true);
            for (Map<ResourceLocation, String> peer : java.util.List.of(Map.of(channel, protocol),
                    Map.<ResourceLocation, String>of(), Map.of(channel, "0.9.0/gait1"), Map.of(channel, version))) {
                Map<?, ?> rejected = (Map<?, ?>) validate.invoke(null, peer);
                boolean accepted = !rejected.containsKey(channel);
                test.assertTrue(accepted == protocol.equals(peer.get(channel)), name + " for dhb:version=" + peer.get(channel));
            }
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void playerRays(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        Vec3 feet = test.absoluteVec(new Vec3(2.5, 1, 2.5));
        ServerPlayer front = player(level, feet, 12, "DhbFront");
        ServerPlayer rear = player(level, feet.add(0, 0, 2), 1, "DhbRear");
        try {
            AABB frontBox = front.getBoundingBox();
            AABB rearBox = rear.getBoundingBox();
            test.assertTrue(Math.abs(frontBox.getXsize() - .6) < 1e-6
                    && Math.abs(frontBox.getYsize() - 1.8) < 1e-6, "standing collision dimensions");
            Hit head = clip(front, 0, 1.62);
            Hit torso = clip(front, 0, 1.05);
            test.assertTrue(head != null && head.getHead(), "standing head");
            test.assertTrue(torso != null && !torso.getHead(), "standing torso");
            checkShieldUse(test, front);
            // The rear player looks north at the front player's head from two blocks away.
            rear.setYRot(180);
            rear.setYHeadRot(180);
            test.assertTrue(EntitySelection.canPickForAttack(rear, front), "melee must select visible front player");
            BlockPos meleeWall = BlockPos.containing(feet.add(0, rear.getEyeHeight(), 1));
            level.setBlockAndUpdate(meleeWall, Blocks.STONE.defaultBlockState());
            test.assertFalse(EntitySelection.canPickForAttack(rear, front), "stone must block melee selection");
            level.removeBlock(meleeWall, false);

            Vec3 start = feet.add(.37, 1.25, -2);
            Vec3 end = start.add(0, 0, 5);
            test.assertTrue(frontBox.clip(start, end).isEmpty(), "shoulder ray must miss collision box");
            Arrow arrow = new Arrow(level, start.x, start.y, start.z);
            Predicate<Entity> targets = entity -> entity == front || entity == rear;
            AABB narrow = new AABB(start, end).inflate(.001);
            EntityHitResult shoulder = ProjectileUtil.getEntityHitResult(level, arrow, start, end, narrow, targets, 0f);
            test.assertTrue(shoulder != null && shoulder.getEntity() == front
                    && !frontBox.contains(shoulder.getLocation()), "shoulder outside broad-phase and physical AABB");

            Vec3 origin = feet.add(0, 1.05, 0);
            Vec3 pastRear = origin.add(0, 0, 3);
            AABB torsoRay = new AABB(origin, pastRear).inflate(.001);
            EntityHitResult rearOnly = ProjectileUtil.getEntityHitResult(arrow, origin, pastRear, torsoRay, e -> e == rear, 9);
            test.assertTrue(rearOnly != null && rearOnly.getEntity() == rear, "same ray must reach rear torso");
            EntityHitResult atOrigin = ProjectileUtil.getEntityHitResult(arrow, origin, pastRear, torsoRay, targets, 9);
            test.assertTrue(atOrigin != null && atOrigin.getEntity() == front && atOrigin.getLocation().equals(origin),
                    "pick must keep the zero-distance front torso contact");

            // Turn sideways. At rest the legs overlap along this ray; a stride separates them along X.
            front.setYRot(90);
            front.yBodyRot = 90;
            front.tickCount++;
            test.assertTrue(clip(front, 0, .42) != null, "side-on neutral legs must intercept center ray");
            walkIntoPosition(front);
            test.assertTrue(clip(front, -.42, .42) != null && clip(front, .42, .42) != null, "ray on each walking leg");
            test.assertTrue(clip(front, 0, .42) == null, "center ray between walking legs");

            start = feet.add(0, .42, -2);
            end = start.add(0, 0, 5);
            narrow = new AABB(start, end).inflate(.001);
            test.assertTrue(frontBox.clip(start, end).isPresent(), "gap ray must cross front collision box");
            EntityHitResult throughGap = ProjectileUtil.getEntityHitResult(arrow, start, end, narrow, targets, 25);
            test.assertTrue(throughGap != null && throughGap.getEntity() == rear, "pick rear player through front gap");
            arrow.setPos(start);
            arrow.setDeltaMovement(end.subtract(start));
            HitResult clear = ProjectileUtil.getHitResultOnMoveVector(arrow, targets);
            test.assertTrue(clear instanceof EntityHitResult hit && hit.getEntity() == rear, "unobstructed projectile hits rear");
            BlockPos wall = BlockPos.containing(feet.add(0, .42, 1));
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            HitResult blocked = ProjectileUtil.getHitResultOnMoveVector(arrow, targets);
            test.assertTrue(blocked instanceof net.minecraft.world.phys.BlockHitResult hit && hit.getBlockPos().equals(wall),
                    "stone between players occludes rear target");
            test.assertTrue(frontBox.equals(front.getBoundingBox()) && rearBox.equals(rear.getBoundingBox()),
                    "pose and targeting must preserve both physical AABBs");
            test.succeed();
        } finally {
            level.removePlayerImmediately(front, Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(rear, Entity.RemovalReason.DISCARDED);
        }
    }

    static void walkIntoPosition(ServerPlayer player) {
        Vec3 destination = player.position();
        tickGait(player);
        // Five full-speed movement samples return the player to the same ray at a known stride.
        for (double offset : new double[]{.5, 1, .75, .375, 0}) {
            player.setPos(destination.add(offset, 0, 0));
            tickGait(player);
        }
    }

    private static void tickGait(ServerPlayer player) {
        player.tickCount++;
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, player));
    }

    private static void checkShieldUse(GameTestHelper test, ServerPlayer front) {
        int tick = front.tickCount;
        front.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        int arm = front.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 2 : 3;
        Matrix4d lowered = new Matrix4d(Hitboxes.boxes(front).get(arm).getFrame());
        front.startUsingItem(InteractionHand.MAIN_HAND);
        test.assertTrue(front.isUsingItem() && !lowered.equals(Hitboxes.boxes(front).get(arm).getFrame(), .01),
                "raising held shield must immediately move its arm");
        front.stopUsingItem();
        test.assertTrue(!front.isUsingItem() && lowered.equals(Hitboxes.boxes(front).get(arm).getFrame(), 1e-8),
                "lowering held shield must restore arm before next tick");
        test.assertTrue(front.tickCount == tick, "shield transitions must occur in one player tick");
        front.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    static ServerPlayer player(ServerLevel level, Vec3 feet, int id, String name) {
        FakePlayer player = new FakePlayer(level, new GameProfile(new UUID(0, id), name));
        player.moveTo(feet.x, feet.y, feet.z, 0, 0);
        player.yBodyRot = 0;
        level.addNewPlayer(player);
        return player;
    }

    private static Hit clip(ServerPlayer player, double x, double y) {
        Vec3 start = player.position().add(x, y, -2);
        return Hitboxes.clip(player, start, start.add(0, 0, 4));
    }
}
