package net.natural.motionblur.config;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public class KeybindingManager {
    private static KeyMapping toggleKeybinding;

    public static void registerKeybindings() {
        // The key starts as the configured toggle key, which the config screen can change later
        InputConstants.Key key = ConfigManager.getConfig().getToggleKey();
        toggleKeybinding = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "Toggle Motion Blur",
                key.getType(),
                key.getValue(),
                KeyMapping.Category.MISC));

        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            while (toggleKeybinding.consumeClick()) {
                toggleMotionBlur();
            }
        });
    }

    private static void toggleMotionBlur() {
        ConfigEntries config = ConfigManager.getConfig();
        config.enabled = !config.enabled;
        ConfigManager.saveConfig();
    }

    public static void updateKeybinding() {
        toggleKeybinding.setKey(ConfigManager.getConfig().getToggleKey());
        KeyMapping.resetMapping();
    }
}
