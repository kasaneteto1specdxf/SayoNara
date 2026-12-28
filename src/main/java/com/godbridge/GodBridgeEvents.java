package com.godbridge;

import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public class GodBridgeEvents {
    private final GodBridgeController controller;
    private final GodBridgeKeybinds keys;
    private final DiagonalGodBridgeController diagonal;

    GodBridgeEvents(GodBridgeController controller, GodBridgeKeybinds keys,
                    DiagonalGodBridgeController diagonal) {
        this.controller = controller;
        this.keys = keys;
        this.diagonal = diagonal;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        keys.handle(controller, diagonal);
        controller.tick();
        diagonal.tick();
    }

    /** While either mode is active, block manual right clicks except its own placement. */
    @SubscribeEvent
    public void onInteract(PlayerInteractEvent e) {
        boolean normalOwnClick = controller.enabled && controller.placement.ownClick;
        boolean diagonalOwnClick = diagonal.enabled && diagonal.placement.ownClick;
        if ((controller.enabled || diagonal.enabled) && e.world.isRemote
                && !normalOwnClick && !diagonalOwnClick
                && e.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            e.setCanceled(true);
        }
    }
}
