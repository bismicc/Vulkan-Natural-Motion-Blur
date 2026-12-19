package net.natural.motionblur.config;

import com.mojang.brigadier.arguments.FloatArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public class CommandManager {

    public static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            // Open config screen
            dispatcher.register(ClientCommands.literal("motionblur")
                    .executes(context -> {
                        ConfigManager.openConfigScreen();
                        return 1;
                    })
                    .then(ClientCommands.argument("strength", FloatArgumentType.floatArg())
                            .executes(context -> setMotionBlurStrength(FloatArgumentType.getFloat(context, "strength")))));

            dispatcher.register(ClientCommands.literal("mb")
                    .executes(context -> dispatcher.execute("motionblur", context.getSource()))
                    .then(ClientCommands.argument("strength", FloatArgumentType.floatArg())
                            .executes(context -> setMotionBlurStrength(FloatArgumentType.getFloat(context, "strength")))));
        });
    }

    private static int setMotionBlurStrength(float strength) {
        if (strength < -1000 || strength > 1000) {
            Minecraft client = Minecraft.getInstance();
            assert client.player != null;
            client.player.sendSystemMessage(Component.literal("§cInvalid motion blur strength! Value must be under 1000."));
            return 0;
        }

        // Strength is read by the renderer every frame, so no shader update is needed here
        ConfigManager.getConfig().motionBlurStrength = strength;
        ConfigManager.saveConfig();
        Minecraft client = Minecraft.getInstance();
        assert client.player != null;
        client.player.sendSystemMessage(Component.literal("Motion blur strength set to " + strength));
        return 1;
    }
}
