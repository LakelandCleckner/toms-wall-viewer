package io.github.lakelandcleckner.tmwallview;

import net.minecraft.commands.Commands;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientSetup {
    private ClientSetup() {}
    public static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, RegisterClientCommandsEvent.class, e -> e.getDispatcher().register(
                Commands.literal("tmicons").executes(ctx -> { IconExporter.start(); return 1; })));
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ClientTickEvent.Post.class, e -> IconExporter.tick());
    }
}
