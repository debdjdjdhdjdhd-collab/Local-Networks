package ln;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

/** Server se baat karne wala code (isme Minecraft ki koi class nahi). */
public final class Net {
    public record World(String id, String name, String owner, String version) {}

    private final String host;
    private final int port;

    public Net(String address) {
        int i = address.lastIndexOf(':');
        host = i < 0 ? address : address.substring(0, i);
        port = i < 0 ? 25599 : Integer.parseInt(address.substring(i + 1).trim());
    }

    private Socket open(String... parts) throws IOException {
        Socket s = new Socket();
        s.connect(new InetSocketAddress(host, port), 8000);
        send(s, String.join("\t", Arrays.stream(parts).map(p -> p.replaceAll("[\t\r\n]", " ")).toList()));
        return s;
    }

    public static void send(Socket s, String line) throws IOException {
        s.getOutputStream().write((line + "\n").getBytes(StandardCharsets.UTF_8));
    }

    /** Byte-by-byte padhta hai taaki aage ka game data kho na jaye. */
    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int c; (c = in.read()) != '\n'; ) {
            if (c < 0) return null;
            b.write(c);
        }
        return b.toString(StandardCharsets.UTF_8);
    }

    public List<World> list() throws IOException {
        try (Socket s = open("LIST")) {
            s.setSoTimeout(8000);
            List<World> out = new ArrayList<>();
            for (String l; (l = readLine(s.getInputStream())) != null && !l.equals("END"); ) {
                String[] p = l.split("\t", -1);
                if (p.length == 5) out.add(new World(p[1], p[2], p[3], p[4]));
            }
            return out;
        }
    }

    /** LAN pe khuli world ko online karta hai. Return: band karne wala handle. */
    public Closeable host(String name, String pass, String version, String owner, int lanPort) throws IOException {
        Socket control = open("HOST", name, pass, version, owner);
        String ok = readLine(control.getInputStream());
        if (ok == null || !ok.startsWith("OK")) { control.close(); throw new IOException(ok == null ? "Server se jawab nahi" : ok.substring(ok.indexOf('\t') + 1)); }
        thread(() -> {
            try (control) {
                for (String l; (l = readLine(control.getInputStream())) != null; ) {
                    if (!l.startsWith("CONN\t")) continue;
                    Socket remote = open("DATA", l.substring(5));
                    pipe(remote, new Socket(InetAddress.getLoopbackAddress(), lanPort));
                }
            } catch (IOException ignored) {}
        });
        return control;
    }

    /** Password check karke local port deta hai; game 127.0.0.1:port se connect kare. */
    public int join(String id, String pass) throws IOException {
        Socket remote = open("JOIN", id, pass);
        remote.setSoTimeout(10000);
        String reply = readLine(remote.getInputStream());
        if (reply == null || !reply.equals("OK")) {
            remote.close();
            throw new IOException(reply == null ? "Server se jawab nahi" : reply.substring(reply.indexOf('\t') + 1));
        }
        remote.setSoTimeout(0);
        ServerSocket local = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        local.setSoTimeout(60000);
        thread(() -> {
            try (local) { pipe(local.accept(), remote); }
            catch (IOException e) { try { remote.close(); } catch (IOException ignored) {} }
        });
        return local.getLocalPort();
    }

    public Socket chat(String name, String country, Consumer<String> onMessage) throws IOException {
        Socket s = open("CHAT", name, country);
        thread(() -> {
            try {
                for (String l; (l = readLine(s.getInputStream())) != null; ) {
                    String[] p = l.split("\t", 4);
                    if (p.length == 4) onMessage.accept("[" + p[1] + "] " + p[2] + ": " + p[3]);
                }
            } catch (IOException ignored) {}
        });
        return s;
    }

    private static void pipe(Socket a, Socket b) {
        thread(() -> copy(a, b));
        thread(() -> copy(b, a));
    }

    private static void copy(Socket from, Socket to) {
        try (from; to) { from.getInputStream().transferTo(to.getOutputStream()); }
        catch (IOException ignored) {}
    }

    public static void thread(Runnable r) {
        Thread t = new Thread(r, "localnetworks");
        t.setDaemon(true);
        t.start();
    }
}
