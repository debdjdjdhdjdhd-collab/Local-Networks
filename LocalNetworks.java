package ln;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import java.io.Closeable;
import java.nio.file.*;

public class LocalNetworks implements ClientModInitializer {
    public static Closeable hosting;

    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof TitleScreen || screen instanceof PauseScreen) {
                Screens.getButtons(screen).add(Button.builder(Component.literal("LocalNetworks"),
                        b -> client.setScreen(new LnScreen(screen))).bounds(6, 6, 100, 20).build());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> stopHosting());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> stopHosting());
    }

    public static void stopHosting() {
        try { if (hosting != null) hosting.close(); } catch (Exception ignored) {}
        hosting = null;
    }

    /** config/localnetworks.txt me server ka address likho. */
    public static String serverAddress() {
        Path f = FabricLoader.getInstance().getConfigDir().resolve("localnetworks.txt");
        try {
            if (!Files.exists(f)) Files.writeString(f, "127.0.0.1:25599");
            return Files.readString(f).trim();
        } catch (Exception e) {
            return "127.0.0.1:25599";
        }
    }
}
