package io.github.lakelandcleckner.tmwallview;

import com.tom.peripherals.block.entity.MonitorBlockEntity;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> server: a touch, scroll or key on a monitor block, at a pixel inside that block. */
public record WallInputPayload(BlockPos pos, String kind, int x, int y, int param) implements CustomPacketPayload {
    public static final Type<WallInputPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TmWallView.MODID, "input"));
    public static final StreamCodec<FriendlyByteBuf, WallInputPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, WallInputPayload::pos,
            ByteBufCodecs.STRING_UTF8, WallInputPayload::kind,
            ByteBufCodecs.VAR_INT, WallInputPayload::x,
            ByteBufCodecs.VAR_INT, WallInputPayload::y,
            ByteBufCodecs.VAR_INT, WallInputPayload::param,
            WallInputPayload::new);
    private static final Set<String> EVENTS = Set.of("mouse_scroll", "char", "key", "key_up", "mouse_move", "mouse_leave");
    private static final java.util.Map<java.util.UUID, Long> LAST_MOVE = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handleServer(WallInputPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            Level lvl = sp.level();
            BlockPos pos = msg.pos();
            if (msg.kind().equals("mouse_move")) {   // cap hover traffic per player (client already throttles)
                long now = System.currentTimeMillis();
                Long last = LAST_MOVE.get(sp.getUUID());
                if (last != null && now - last < 40) return;
                LAST_MOVE.put(sp.getUUID(), now);
            }
            if (!lvl.isLoaded(pos) || sp.blockPosition().distSqr(pos) > 64 * 64) return;
            BlockEntity be = lvl.getBlockEntity(pos);
            if (!(be instanceof MonitorBlockEntity mon) || mon.width <= 0) return;
            int w = mon.width;
            int px = Math.max(0, Math.min(w - 1, msg.x()));
            int py = Math.max(0, Math.min(w - 1, msg.y()));
            if (msg.kind().equals("touch")) {
                Direction side = mon.getDirection();
                double[] h = hitFor(side, px, py, w);
                mon.onBlockActivated(side, h[0], h[1], h[2], msg.param() != 0);
            } else if (EVENTS.contains(msg.kind())) {
                mon.event(msg.kind(), px, py, msg.param());
            }
        });
    }

    /** Inverse of MonitorBlockEntity.getMonitorPixel: a hit point inside the block for pixel (px, py). */
    static double[] hitFor(Direction side, int px, int py, int w) {
        double xf = (px + 0.5) / w, yf = (py + 0.5) / w;
        double x = 0.5, y = 0.5, z = 0.5;
        if (side.getAxis() != Direction.Axis.Y) {
            double xPos = xf;
            if ((side.getAxisDirection() == Direction.AxisDirection.NEGATIVE) != (side.getAxis() == Direction.Axis.X)) xPos = 1.0 - xPos;
            y = 1.0 - yf;
            if (side.getAxis() == Direction.Axis.Z) x = xPos; else z = xPos;
        } else {
            x = xf;
            z = side == Direction.DOWN ? 1.0 - yf : yf;
        }
        return new double[] { x, y, z };
    }
}
