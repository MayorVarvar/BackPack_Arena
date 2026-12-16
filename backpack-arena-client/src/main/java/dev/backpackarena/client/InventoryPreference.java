package dev.backpackarena.client;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

public final class InventoryPreference {
    private static final Path DISABLED = FabricLoader.getInstance().getConfigDir()
            .resolve("backpackarena-inventory.disabled");
    private static boolean enabled;

    private InventoryPreference() {}

    static void register() {
        enabled = !Files.exists(DISABLED);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) ->
                dispatcher.register(literal("ba-inventory")
                        .executes(ctx -> report(ctx.getSource()))
                        .then(literal("on").executes(ctx -> change(ctx.getSource(), true)))
                        .then(literal("off").executes(ctx -> change(ctx.getSource(), false)))));
    }

    public static boolean enabled() { return enabled; }

    private static int change(FabricClientCommandSource source, boolean useArena) {
        try {
            if (useArena) Files.deleteIfExists(DISABLED);
            else Files.writeString(DISABLED, "off\n");
            enabled = useArena;
            return report(source);
        } catch (IOException e) {
            source.sendError(Component.literal("Не удалось сохранить настройку инвентаря: " + e.getMessage()));
            return 0;
        }
    }

    private static int report(FabricClientCommandSource source) {
        source.sendFeedback(Component.literal("Инвентарь Backpack Arena " + (enabled ? "включён" : "выключен")
                + ". /ba-inventory on или /ba-inventory off"));
        return 1;
    }
}
