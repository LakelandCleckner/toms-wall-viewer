package io.github.lakelandcleckner.tmwallview;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/**
 * /tmicons: renders every item's inventory icon (16x16) and writes it as a tiny palette file
 * to <game dir>/tm_icons/<namespace>/<path>.bin for the ComputerCraft "inv" app.
 * Format: 'T', n (palette size 1..255), n*3 bytes RGB, then RLE pairs (run 1..255, index) for 256 pixels.
 * Pixels are pre-blended onto the app's slot colour.
 */
public final class IconExporter {
    private static final int BG = 0x17181C;
    private static final int GRID = 16, CELL = 32, SIZE = GRID * CELL;
    private static List<Item> queue;
    private static int pos, failed;
    private static Path outDir;
    private static ExecutorService io;
    private static final AtomicInteger written = new AtomicInteger();
    private static TextureTarget target;

    private IconExporter() {}

    public static void start() {
        Minecraft mc = Minecraft.getInstance();
        if (queue != null) { msg("Icon export already running"); return; }
        queue = new ArrayList<>();
        for (Item it : BuiltInRegistries.ITEM) if (it != Items.AIR) queue.add(it);
        pos = 0; failed = 0; written.set(0);
        outDir = mc.gameDirectory.toPath().resolve("tm_icons");
        io = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "tm_icons writer"); t.setDaemon(true); return t; });
        msg("Exporting " + queue.size() + " item icons to " + outDir + " ...");
    }

    private static void msg(String s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("[tm_icons] " + s), false);
    }

    public static void tick() {
        if (queue == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { queue = null; return; }
        int n = Math.min(GRID * GRID, queue.size() - pos);
        if (n <= 0) { finish(); return; }
        List<Item> batch = queue.subList(pos, pos + n);
        pos += n;
        try {
            renderBatch(mc, batch);
        } catch (Throwable t) {
            failed += n;
        } finally {
            mc.getMainRenderTarget().bindWrite(true);
        }
        if ((pos / (GRID * GRID)) % 20 == 0) mc.player.displayClientMessage(Component.literal("[tm_icons] " + pos + " / " + queue.size()), true);
    }

    private static void renderBatch(Minecraft mc, List<Item> batch) {
        if (target == null) target = new TextureTarget(SIZE, SIZE, true, Minecraft.ON_OSX);
        target.setClearColor(0f, 0f, 0f, 0f);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, SIZE, SIZE, 0, 1000f, 21000f), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.translation(0f, 0f, -11000f);
        RenderSystem.applyModelViewMatrix();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        boolean[] ok = new boolean[batch.size()];
        for (int i = 0; i < batch.size(); i++) {
            try {
                g.renderItem(new ItemStack(batch.get(i)), (i % GRID) * CELL, (i / GRID) * CELL);
                g.flush();
                ok[i] = true;
            } catch (Throwable t) {
                failed++;
            }
        }
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        NativeImage img = new NativeImage(SIZE, SIZE, false);
        RenderSystem.bindTexture(target.getColorTextureId());
        img.downloadTexture(0, false);
        img.flipY();
        Map<ResourceLocation, int[]> out = new LinkedHashMap<>();
        for (int i = 0; i < batch.size(); i++) {
            if (!ok[i]) continue;
            int ox = (i % GRID) * CELL, oy = (i / GRID) * CELL;
            int[] px = new int[256];
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px[y * 16 + x] = img.getPixelRGBA(ox + x, oy + y);
            out.put(BuiltInRegistries.ITEM.getKey(batch.get(i)), px);
        }
        img.close();
        Path dir = outDir;
        io.submit(() -> out.forEach((id, px) -> write(dir, id, px)));
    }

    private static void write(Path dir, ResourceLocation id, int[] abgr) {
        try {
            int[] rgb = new int[256];
            int br = (BG >> 16) & 255, bgc = (BG >> 8) & 255, bb = BG & 255;
            for (int i = 0; i < 256; i++) {
                int c = abgr[i];
                int r = c & 255, gg = (c >> 8) & 255, b = (c >> 16) & 255, a = (c >>> 24) & 255;
                // framebuffer colour is premultiplied by alpha
                r = Math.min(255, r + br * (255 - a) / 255);
                gg = Math.min(255, gg + bgc * (255 - a) / 255);
                b = Math.min(255, b + bb * (255 - a) / 255);
                rgb[i] = (r << 16) | (gg << 8) | b;
            }
            int mask = 0xFFFFFF;
            LinkedHashMap<Integer, Integer> pal;
            while (true) {
                pal = new LinkedHashMap<>();
                for (int c : rgb) { pal.putIfAbsent(c & mask, pal.size()); if (pal.size() > 255) break; }
                if (pal.size() <= 255) break;
                mask = (mask << 1) & 0xFEFEFE & mask;
            }
            ByteArrayOutputStream bo = new ByteArrayOutputStream(300);
            bo.write('T');
            bo.write(pal.size());
            for (int c : pal.keySet()) { bo.write((c >> 16) & 255); bo.write((c >> 8) & 255); bo.write(c & 255); }
            int i = 0;
            while (i < 256) {
                int idx = pal.get(rgb[i] & mask);
                int run = 1;
                while (i + run < 256 && run < 255 && pal.get(rgb[i + run] & mask) == idx) run++;
                bo.write(run); bo.write(idx);
                i += run;
            }
            Path f = dir.resolve(id.getNamespace()).resolve(id.getPath() + ".bin");
            Files.createDirectories(f.getParent());
            Files.write(f, bo.toByteArray());
            written.incrementAndGet();
        } catch (Exception ignored) {
        }
    }

    private static void finish() {
        int total = queue.size();
        queue = null;
        ExecutorService e = io;
        io = null;
        e.shutdown();
        new Thread(() -> {
            try { e.awaitTermination(5, java.util.concurrent.TimeUnit.MINUTES); } catch (InterruptedException ignored) {}
            Minecraft.getInstance().execute(() -> msg("Done: " + written.get() + " icons written (" + failed + " failed of " + total + "). Copy the tm_icons folder into the computer's folder and rename it to icons."));
        }, "tm_icons finish").start();
    }
}
