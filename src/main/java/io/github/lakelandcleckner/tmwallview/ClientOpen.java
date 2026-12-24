package io.github.lakelandcleckner.tmwallview;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public final class ClientOpen {
    private ClientOpen() {}
    public static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.setScreen(new WallScreen(pos)));
    }
}
