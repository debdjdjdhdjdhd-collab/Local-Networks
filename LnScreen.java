package ln;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.HttpUtil;

import java.net.Socket;
import java.util.*;

public class LnScreen extends Screen {
    private static final String VERSION = "1.21.11";
    private static final List<String> messages = new ArrayList<>();

    private final Screen parent;
    private final Net net = new Net(LocalNetworks.serverAddress());
    private List<Net.World> worlds = List.of();
    private Socket chat;
    private EditBox pass, search, message;
    private final List<Button> rows = new ArrayList<>();
    private String query = "";
    private String status = "";
    private int tab = 0, page = 0;
    private boolean loaded;

    public LnScreen(Screen parent) {
        super(Component.literal("LocalNetworks"));
        this.parent = parent;
    }

    private Button button(String text, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
    }

    private void open(int t) { tab = t; status = ""; rebuildWidgets(); }

    /** Network ka kaam alag thread pe, taaki game na atke. */
    private interface Job { void run() throws Exception; }
    private void async(Job job) {
        Net.thread(() -> {
            try { job.run(); }
            catch (Exception e) { minecraft.execute(() -> status = "Error: " + e.getMessage()); }
        });
    }

    @Override
    protected void init() {
        int left = width / 2 - 155;
        button("Worlds", left, 24, 100, () -> open(0));
        button("Chat", left + 105, 24, 100, () -> open(1));
        button("Mods / Help", left + 210, 24, 100, () -> open(2));
        button("Back", width / 2 - 50, height - 26, 100, this::onClose);

        if (tab == 0) initWorlds(left);
        if (tab == 1) initChat(left);
        if (tab == 2) {
            button("1.21.11 ke mods dekho (Modrinth)", left, 56, 310,
                    () -> ConfirmLinkScreen.confirmLinkNow(this, "https://modrinth.com/mods?v=1.21.11&g=categories:fabric"));
        }
    }

    /** Left: My Worlds. Right: Local Worlds + search. */
    private void initWorlds(int left) {
        int right = left + 115;
        if (minecraft.getSingleplayerServer() == null) {
            button("My Worlds", left, 60, 105, () -> minecraft.setScreen(new SelectWorldScreen(this)));
        } else if (LocalNetworks.hosting == null) {
            button("Share world", left, 60, 105, this::share);
        } else {
            button("Stop sharing", left, 60, 105, () -> { LocalNetworks.stopHosting(); open(0); });
        }
        pass = new EditBox(font, left, 98, 105, 20, Component.literal("Password"));
        pass.setHint(Component.literal("Password"));
        addRenderableWidget(pass);
        button("Refresh", left, 122, 105, this::refresh);

        search = new EditBox(font, right, 60, 195, 20, Component.literal("Search"));
        search.setHint(Component.literal("Search world / player"));
        search.setValue(query);
        search.setResponder(text -> { query = text; page = 0; showWorlds(right); });
        addRenderableWidget(search);
        rows.clear();
        showWorlds(right);
        if (!loaded) { loaded = true; refresh(); }
    }

    /** Sirf list wale buttons badalta hai, taaki search box ka focus na jaye. */
    private void showWorlds(int right) {
        rows.forEach(this::removeWidget);
        rows.clear();
        String q = query.toLowerCase(Locale.ROOT).trim();
        List<Net.World> found = worlds.stream()
                .filter(w -> (w.name() + " " + w.owner()).toLowerCase(Locale.ROOT).contains(q)).toList();
        int perPage = Math.max(1, (height - 154) / 22);
        if (page * perPage >= found.size()) page = 0;
        int y = 84;
        for (Net.World w : found.subList(page * perPage, Math.min(found.size(), (page + 1) * perPage))) {
            rows.add(button(font.plainSubstrByWidth((w.id().equals("0") ? "[Offline] " : "[Online] ") + w.name() + " - " + w.owner(), 185), right, y, 195, () -> join(w)));
            y += 22;
        }
        if (found.size() > perPage) rows.add(button("Next", right + 145, height - 26, 50, () -> { page++; showWorlds(right); }));
    }

    private void refresh() {
        status = "Loading...";
        async(() -> {
            List<Net.World> found = net.list();
            minecraft.execute(() -> {
                worlds = found;
                status = found.isEmpty() ? "Abhi koi world nahi" : "";
                if (tab == 0 && minecraft.screen == this) {
                    String typed = pass.getValue();
                    rebuildWidgets();
                    pass.setValue(typed);
                }
            });
        });
    }

    private void share() {
        String password = pass.getValue();
        if (password.isEmpty()) { status = "Pehle password likho"; return; }
        IntegratedServer server = minecraft.getSingleplayerServer();
        int port = server.isPublished() ? server.getPort() : HttpUtil.getAvailablePort();
        if (!server.isPublished() && !server.publishServer(server.getDefaultGameType(), false, port)) {
            status = "World share nahi ho payi";
            return;
        }
        String name = server.getWorldData().getLevelName();
        String owner = minecraft.getUser().getName();
        status = "Share ho raha hai...";
        async(() -> {
            var handle = net.host(name, password, VERSION, owner, port);
            minecraft.execute(() -> {
                LocalNetworks.stopHosting();
                LocalNetworks.hosting = handle;
                status = "Online hai! Dost ko password batao";
                if (minecraft.screen == this) rebuildWidgets();
            });
        });
    }

    private void join(Net.World w) {
        if (w.id().equals("0")) { status = "World offline hai, owner ke aane ka wait karo"; return; }
        if (minecraft.level != null) { status = "Pehle current world se bahar aao"; return; }
        String password = pass.getValue();
        status = "Connect ho raha hai...";
        async(() -> {
            String address = "127.0.0.1:" + net.join(w.id(), password);
            minecraft.execute(() -> ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(address),
                    new ServerData(w.name(), address, ServerData.Type.OTHER), false, null));
        });
    }

    private void initChat(int left) {
        message = new EditBox(font, left, height - 50, 240, 20, Component.literal("Message"));
        message.setMaxLength(150);
        addRenderableWidget(message);
        button("Send", left + 245, height - 50, 65, () -> {
            String text = message.getValue().trim();
            Socket s = chat;
            if (text.isEmpty() || s == null) return;
            message.setValue("");
            async(() -> Net.send(s, text));
        });
        if (chat == null) {
            String name = minecraft.getUser().getName();
            String region = Locale.getDefault().getCountry();
            async(() -> {
                Socket s = net.chat(name, region, line -> minecraft.execute(() -> {
                    messages.add(line);
                    if (messages.size() > 100) messages.remove(0);
                }));
                minecraft.execute(() -> chat = s);
            });
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
        int left = width / 2 - 155;
        if (tab == 0) {
            g.drawString(font, "My Worlds", left, 49, 0xFFFFFFFF);
            g.drawString(font, "Local Worlds", left + 115, 49, 0xFFFFFFFF);
        }
        if (tab == 1) {
            int lines = Math.max(0, (height - 112) / 11);
            int y = 50;
            for (String m : messages.subList(Math.max(0, messages.size() - lines), messages.size())) {
                g.drawString(font, font.plainSubstrByWidth(m, 310), left, y, 0xFFFFFFFF);
                y += 11;
            }
        }
        if (tab == 2) {
            String[] help = {"Jar ko .minecraft/mods folder me daalo.",
                    "World kholo > Esc > LocalNetworks > password > Share.",
                    "Dost: LocalNetworks > password likho > world pe click.",
                    "Server address: config/localnetworks.txt"};
            for (int i = 0; i < help.length; i++) g.drawString(font, help[i], left, 86 + i * 12, 0xFFAAAAAA);
        }
        g.drawCenteredString(font, status, width / 2, height - 62, 0xFFFFFF55);
    }

    @Override
    public void removed() {
        try { if (chat != null) chat.close(); } catch (Exception ignored) {}
        chat = null;
    }

    @Override
    public void onClose() { minecraft.setScreen(parent); }
}
