package io.github.lakelandcleckner.tmwallview;

import com.tom.peripherals.block.MonitorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(TmWallView.MODID)
public class TmWallView {
    public static final String MODID = "tm_wallview";

    public TmWallView(IEventBus modBus) {
        modBus.addListener(TmWallView::registerPayloads);
        NeoForge.EVENT_BUS.addListener(TmWallView::onRightClick);
        net.neoforged.api.distmarker.Dist d = net.neoforged.fml.loading.FMLEnvironment.dist;
        if (d == net.neoforged.api.distmarker.Dist.CLIENT) ClientSetup.init();
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar reg = event.registrar(MODID).versioned("1").optional();
        reg.playToServer(WallInputPayload.TYPE, WallInputPayload.CODEC, WallInputPayload::handleServer);
    }

    private static void onRightClick(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        Player p = e.getEntity();
        if (!p.isShiftKeyDown() || !p.getMainHandItem().isEmpty()) return;
        BlockPos pos = e.getPos();
        BlockState st = e.getLevel().getBlockState(pos);
        if (!(st.getBlock() instanceof MonitorBlock)) return;
        if (e.getFace() != st.getValue(BlockStateProperties.FACING)) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        if (e.getLevel().isClientSide()) ClientOpen.open(pos);
    }
}
