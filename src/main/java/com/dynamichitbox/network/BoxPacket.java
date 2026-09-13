package com.dynamichitbox.network;

import com.dynamichitbox.hitbox.BoxPart;
import com.dynamichitbox.hitbox.BoxState;
import net.minecraft.network.FriendlyByteBuf;

/** S2C 数据包：碰撞箱状态 + debug 渲染标志 */
public class BoxPacket {
    public final BoxState state;
    public final boolean debug;

    public BoxPacket(BoxState state, boolean debug) {
        this.state = state;
        this.debug = debug;
    }

    public static void encode(BoxPacket p, FriendlyByteBuf b) {
        b.writeBoolean(p.debug);
        BoxState s = p.state;
        b.writeInt(s.entityId);
        b.writeBoolean(s.active);
        if (s.active) {
            b.writeFloat(s.w);
            b.writeFloat(s.h);
            b.writeInt(s.parts.size());
            for (BoxPart part : s.parts) {
                b.writeFloat(part.w);
                b.writeFloat(part.h);
                b.writeDouble(part.dx);
                b.writeDouble(part.dy);
                b.writeDouble(part.dz);
            }
        }
    }

    public static BoxPacket decode(FriendlyByteBuf b) {
        boolean debug = b.readBoolean();
        BoxState s = new BoxState();
        s.entityId = b.readInt();
        s.active = b.readBoolean();
        if (s.active) {
            s.w = b.readFloat();
            s.h = b.readFloat();
            int n = b.readInt();
            for (int i = 0; i < n; i++) {
                float w = b.readFloat(), h = b.readFloat();
                double dx = b.readDouble(), dy = b.readDouble(), dz = b.readDouble();
                s.parts.add(new BoxPart(w, h, dx, dy, dz));
            }
        }
        return new BoxPacket(s, debug);
    }
}
