package io.github.lakelandcleckner.tmwallview;

import com.tom.peripherals.block.MonitorBlock;
import com.tom.peripherals.block.entity.MonitorBlockEntity;
import com.tom.peripherals.screen.TextureCacheImpl;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Full-screen view of a Tom's Peripherals monitor wall. Clicks become touches, scroll and keys are forwarded. */
public class WallScreen extends Screen {
    private final BlockPos start;
    private Direction facing;
    private BlockPos right, up;
    private final Map<Long, BlockPos> cells = new HashMap<>();   // key (i,j) -> block
    private int minI, maxI, minJ, maxJ;
    private int ox, oy, cell;
    private int scanTimer;
    private boolean noServer;
    // hover: last sent position, so moves go out at most every HOVER_MS and only when they change
    private static final long HOVER_MS = 80;
    private int[] lastHover;
    private long lastHoverAt;

    public WallScreen(BlockPos start) {
        super(Component.literal("Monitor"));
        this.start = start;
    }

    private static long key(int i, int j) { return ((long) i << 32) | (j & 0xffffffffL); }

    private boolean scan() {
        Level lvl = minecraft.level;
        if (lvl == null) return false;
        BlockState st = lvl.getBlockState(start);
        BlockEntity be0 = lvl.getBlockEntity(start);
        if (!(st.getBlock() instanceof MonitorBlock) || !(be0 instanceof MonitorBlockEntity mon)) return false;
        facing = st.getValue(BlockStateProperties.FACING);
        right = mon.getOffset(1, 0, facing).subtract(start);
        up = mon.getOffset(0, 1, facing).subtract(start);
        cells.clear();
        minI = maxI = minJ = maxJ = 0;
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[] { 0, 0 });
        cells.put(key(0, 0), start);
        int[][] dirs = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
        while (!q.isEmpty() && cells.size() < 400) {
            int[] c = q.poll();
            for (int[] d : dirs) {
                int i = c[0] + d[0], j = c[1] + d[1];
                if (Math.abs(i) > 32 || Math.abs(j) > 32 || cells.containsKey(key(i, j))) continue;
                BlockPos p = start.offset(right.getX() * i + up.getX() * j, right.getY() * i + up.getY() * j, right.getZ() * i + up.getZ() * j);
                BlockState s = lvl.getBlockState(p);
                if (s.getBlock() instanceof MonitorBlock && s.getValue(BlockStateProperties.FACING) == facing) {
                    cells.put(key(i, j), p);
                    q.add(new int[] { i, j });
                    minI = Math.min(minI, i); maxI = Math.max(maxI, i);
                    minJ = Math.min(minJ, j); maxJ = Math.max(maxJ, j);
                }
            }
        }
        return true;
    }

    private void layout() {
        int cols = maxI - minI + 1, rows = maxJ - minJ + 1;
        cell = Math.max(1, Math.min((width - 8) / cols, (height - 22) / rows));
        ox = (width - cell * cols) / 2;
        oy = 14 + (height - 14 - cell * rows) / 2;
    }

    @Override
    protected void init() {
        if (!scan()) { onClose(); return; }
        layout();
    }

    @Override
    public void tick() {
        if (++scanTimer >= 40) {
            scanTimer = 0;
            if (!scan()) { onClose(); return; }
            layout();
        }
        if (minecraft.player != null && minecraft.player.blockPosition().distSqr(start) > 60 * 60) onClose();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xF0000000);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        Level lvl = minecraft.level;
        if (lvl == null || facing == null) return;
        for (int i = minI; i <= maxI; i++) {
            for (int j = minJ; j <= maxJ; j++) {
                BlockPos p = cells.get(key(i, j));
                if (p == null) continue;
                if (!(lvl.getBlockEntity(p) instanceof MonitorBlockEntity mon) || mon.screen.length == 0 || mon.width <= 0) continue;
                if (mon.clientCache == null) mon.clientCache = new TextureCacheImpl(mon);
                ResourceLocation tex = mon.clientCache.getTexture();
                if (tex == null) continue;
                int sx = ox + (i - minI) * cell, sy = oy + (maxJ - j) * cell;
                g.blit(tex, sx, sy, cell, cell, 0f, 0f, mon.width, mon.width, mon.width, mon.width);
            }
        }
        hover(mx, my);
        if (noServer) g.drawCenteredString(font, "The server needs the tm_wallview mod for input", width / 2, height - 10, 0xFF6060);
        g.drawCenteredString(font, "Esc to close  |  click = touch  |  wheel = scroll  |  typing goes to the computer", width / 2, 3, 0xA0A0A0);
    }

    /** screen point -> {block i, block j, pixel x, pixel y} or null */
    private int[] pick(double mx, double my) {
        if (cell <= 0) return null;
        double fx = (mx - ox) / cell, fy = (my - oy) / cell;
        if (fx < 0 || fy < 0) return null;
        int ci = (int) Math.floor(fx), cj = (int) Math.floor(fy);
        int i = minI + ci, j = maxJ - cj;
        if (i > maxI || j < minJ) return null;
        BlockPos p = cells.get(key(i, j));
        if (p == null || !(minecraft.level.getBlockEntity(p) instanceof MonitorBlockEntity mon) || mon.width <= 0) return null;
        int px = (int) Math.floor((fx - ci) * mon.width), py = (int) Math.floor((fy - cj) * mon.width);
        return new int[] { i, j, px, py };
    }

    private void send(String kind, int[] at, int param) {
        BlockPos p = cells.get(key(at[0], at[1]));
        if (p == null || minecraft.getConnection() == null) return;
        if (!minecraft.getConnection().hasChannel(WallInputPayload.TYPE)) { noServer = true; return; }
        PacketDistributor.sendToServer(new WallInputPayload(p, kind, at[2], at[3], param));
    }

    /** Sends the cursor's wall pixel as tm_monitor_mouse_move (throttled), or tm_monitor_mouse_leave when it leaves the wall. */
    private void hover(double mx, double my) {
        int[] at = pick(mx, my);
        if (at == null) {
            if (lastHover != null) { send("mouse_leave", lastHover, 0); lastHover = null; }
            return;
        }
        if (lastHover != null && java.util.Arrays.equals(at, lastHover)) return;
        long now = Util.getMillis();
        if (now - lastHoverAt < HOVER_MS) return;   // the next frame after the window sends the latest position
        lastHoverAt = now;
        lastHover = at;
        send("mouse_move", at, 0);
    }

    @Override
    public void removed() {
        if (lastHover != null) { send("mouse_leave", lastHover, 0); lastHover = null; }
        super.removed();
    }

    private int[] anyCell() {
        return new int[] { 0, 0, 0, 0 };
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int[] at = pick(mx, my);
        if (at != null && (button == 0 || button == 1)) { send("touch", at, 0); return true; }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy == 0) return false;
        int[] at = pick(mx, my);
        send("mouse_scroll", at != null ? at : anyCell(), sy > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        send("key", anyCell(), key);
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (key != GLFW.GLFW_KEY_ESCAPE) send("key_up", anyCell(), key);
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (c >= 32 && c < 127) send("char", anyCell(), c);
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
