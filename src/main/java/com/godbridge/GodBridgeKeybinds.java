package com.godbridge;

import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import org.lwjgl.input.Keyboard;

final class GodBridgeKeybinds {
    private final KeyBinding toggle = bind("Toggle GodBridge", Keyboard.KEY_G);
    private final KeyBinding diagonal = bind("Diagonal Godbridge", Keyboard.KEY_V);
    private final KeyBinding mode = bind("Switch clicking mode", Keyboard.KEY_H);
    private final KeyBinding direction = bind("Switch bridge direction", Keyboard.KEY_J);
    private final KeyBinding camera = bind("Toggle automatic camera", Keyboard.KEY_K);
    private final KeyBinding hud = bind("Toggle HUD", Keyboard.KEY_L);

    private static KeyBinding bind(String name, int key) {
        KeyBinding b = new KeyBinding(name, key, "GodBridge");
        ClientRegistry.registerKeyBinding(b);
        return b;
    }

    void handle(GodBridgeController c, DiagonalGodBridgeController d) {
        while (toggle.isPressed()) {
            if (d.enabled) d.stop("Diagonal Godbridge: OFF (normal mode selected)");
            c.toggle();
        }
        while (diagonal.isPressed()) d.toggle();
        while (mode.isPressed()) c.nextMode();
        while (direction.isPressed()) c.nextDirection();
        while (camera.isPressed()) c.toggleCamera();
        while (hud.isPressed()) c.toggleHud();
    }
}
