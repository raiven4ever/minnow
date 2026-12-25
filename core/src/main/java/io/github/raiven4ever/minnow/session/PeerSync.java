package io.github.raiven4ever.minnow.session;

import java.io.IOException;
import java.net.*;
import java.util.concurrent.atomic.AtomicReference;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.concurrent.*;
import java.util.function.Consumer;
import javax.net.ssl.SSLContext;

/** One trusted counterpart. The phone initiates connections, including automatic catch-up. */
public final class PeerSync implements AutoCloseable {
    public record Identity(SSLContext tls, X509Certificate certificate) {}
    public record Status(boolean paired, boolean pairing, String message, String code, String qr, long last) {}
    private static final String TOKEN = "token";
    private static final String ADDRESS = "address";
    private static final String PAIR_COMMAND = "pair";
    private static final String REQUEST = "pair:";
    private final ScheduledExecutorService pool = Executors.newScheduledThreadPool(3);
    private final SyncData data;
    private final Preferences prefs;
    private final Identity identity;
    private final Consumer<Boolean> refresh;
    private final Session session = new Session();
    private final AtomicReference<Boolean> foreground = new AtomicReference<>(false);
    private final AtomicReference<String> message = new AtomicReference<>("Not paired");
    private final AtomicReference<String> invitation = new AtomicReference<>("");
    private final AtomicReference<Pairing> pairing = new AtomicReference<>();
    private final AtomicReference<String> target = new AtomicReference<>("");
    private final AtomicReference<String> pin = new AtomicReference<>("");

    public PeerSync(Platform platform, SyncData data, Identity identity, Consumer<Boolean> refresh) {
        this.data = data;
        this.identity = identity;
        this.refresh = refresh;
        prefs = platform.preferences("pairing");
        if (session.paired()) message.set("Waiting for device");
        if (identity == null) pool.scheduleWithFixedDelay(session::connect, 1, 5, TimeUnit.SECONDS);
        else {
            pool.execute(session::listen);
            pool.execute(session::announce);
        }
    }

    public Status status() {
        Pairing pending = pairing.get();
        boolean valid = pending != null && pending.active();
        String label = pending != null && !valid ? "Pairing expired" : message.get();
        return new Status(session.paired(), valid, label, valid ? pending.code() : "",
                valid ? invitation.get() : "", Long.parseLong(prefs.getString("last", "0")));
    }

    public void setForeground(boolean visible) {
        foreground.set(visible);
        if (visible) syncNow();
        else session.disconnect();
    }

    public void pair(String qr) {
        if (session.paired()) return;
        cancel();
        message.set("Looking for device…");
        pool.execute(() -> new Invitation().prepare(qr));
    }

    public void confirm() {
        Pairing current = pairing.get();
        if (current != null) current.confirm();
    }

    public void cancel() {
        Pairing current = pairing.get();
        pairing.set(null);
        if (current != null) current.cancel();
        invitation.set("");
        target.set("");
        pin.set("");
        session.disconnect();
        message.set(session.paired() ? "Waiting for device" : "Not paired");
    }

    public void revoke() {
        prefs.edit().remove(TOKEN).remove("pin").remove("last").remove(ADDRESS).apply();
        cancel();
    }

    public void syncNow() {
        if (identity == null) pool.execute(session::connect);
        else if (session.paired()) message.set("Waiting for phone…");
    }

    @Override public void close() {
        foreground.set(false);
        cancel();
        session.stop();
        pool.shutdownNow();
    }

    private final class Invitation {
        void prepare(String qr) {
            try {
                if (identity != null) {
                    String address = Lan.interfaces().get(0).getAddress().getHostAddress();
                    Pairing next = new Pairing(Pairing.secret());
                    invitation.set("minnow1:" + address + ":" + PeerChannel.fingerprint(identity.certificate()) + ":" + next.qr);
                    pairing.set(next);
                    message.set("Scan with Minnow or find this PC");
                } else {
                    scan(qr);
                    session.connect();
                }
            } catch (IOException | GeneralSecurityException | IndexOutOfBoundsException failure) {
                message.set("Check your Wi-Fi or pairing code");
            }
        }

        private void scan(String qr) throws IOException {
            String[] parts = qr.split(":");
            if (!qr.isEmpty()) {
                if (parts.length != 4 || !"minnow1".equals(parts[0])) throw new IOException("Invalid code");
                target.set(Lan.parse(parts[1]).getHostAddress());
                pin.set(parts[2]);
                if (!pin.get().matches("[a-f0-9]{64}") || !parts[3].matches("[a-f0-9]{64}")) throw new IOException("Invalid code");
            }
            pairing.set(new Pairing(qr.isEmpty() ? "" : parts[3]));
        }
    }

    private final class Session {
        private final AtomicReference<Socket> active = new AtomicReference<>();
        private final AtomicReference<ServerSocket> listener = new AtomicReference<>();
        private final AtomicReference<DatagramSocket> multicast = new AtomicReference<>();
        private final java.util.concurrent.atomic.AtomicBoolean busy = new java.util.concurrent.atomic.AtomicBoolean();

        boolean paired() { return !prefs.getString(TOKEN,"").isEmpty(); }
        private boolean enabled() {
            Pairing pending = pairing.get();
            return foreground.get() && (paired() || pending != null && pending.active());
        }

        void listen() {
            try (ServerSocket server = new ServerSocket(Lan.PORT)) {
                listener.set(server);
                while (!pool.isShutdown()) {
                    try (Socket raw = server.accept()) {
                        if (!enabled() || !Lan.local(raw.getInetAddress())) continue;
                        active.set(raw);
                        try (PeerChannel link = PeerChannel.host(raw, identity)) {
                            session(link, raw, false);
                        }
                    } catch (IOException | GeneralSecurityException | SecurityException failure) {
                        failed(failure);
                    } finally {
                        active.set(null);
                    }
                }
            } catch (IOException failure) {
                message.set("Sync port unavailable");
            }
        }

        void announce() {
            try (DatagramSocket socket = new DatagramSocket(Lan.PORT)) {
                multicast.set(socket);
                String fingerprint = PeerChannel.fingerprint(identity.certificate());
                while (!pool.isShutdown()) Lan.answer(socket, () -> enabled() ? paired() ? fingerprint : PAIR_COMMAND : null);
            } catch (IOException | GeneralSecurityException failure) {
                message.set("Discovery unavailable");
            }
        }

        void connect() {
            if (!enabled() || !busy.compareAndSet(false,true)) return;
            try (Socket raw = new Socket()) {
                active.set(raw);
                String address = prefs.getString(ADDRESS, target.get());
                String expected = prefs.getString("pin", pin.get());
                InetAddress peer = address.isEmpty() ? Lan.discover(paired() ? expected : PAIR_COMMAND) : Lan.parse(address);
                raw.connect(new InetSocketAddress(peer, Lan.PORT), 2500);
                raw.setSoTimeout(5000);
                try (PeerChannel link = PeerChannel.connect(raw, expected)) {
                    session(link, raw, true);
                }
            } catch (IOException | GeneralSecurityException | SecurityException failure) {
                prefs.edit().remove(ADDRESS).apply();
                failed(failure);
            } finally {
                active.set(null);
                busy.set(false);
            }
        }

        private void failed(Exception failure) {
            if (!enabled()) return;
            Pairing pending = pairing.get();
            if (pending != null && !pending.code().isEmpty()) cancel();
            message.set(paired() ? "Waiting for device" : "Could not connect. Check both apps and Wi-Fi.");
            Platform.debug("Minnow", failure.toString());
        }

        private void session(PeerChannel link, Socket raw, boolean client) throws IOException {
            new Access().check(link, client);
            if (!foreground.get() || !paired()) throw new IOException("Disconnected");
            message.set("Syncing...");
            link.transfer(data, client);
            prefs.edit().putString("last", Long.toString(System.currentTimeMillis()))
                    .putString(ADDRESS, raw.getInetAddress().getHostAddress()).apply();
            message.set("Up to date");
            if (data.consumeChanges()) refresh.accept(true);
        }

        private final class Access {
            private void check(PeerChannel link, boolean client) throws IOException {
                String token = prefs.getString(TOKEN,"");
                Pairing pending = pairing.get();
                if (token.isEmpty() && pending == null) throw new IOException("No active pairing");
                if (client) request(link, token, pending);
                String request = link.in.readUTF();
                if (token.isEmpty()) {
                    if (!pending.active()) throw new IOException("Pairing disabled");
                    token = authorize(link, pending, client, request);
                    finishPairing(pending, link.pin, token);
                } else authenticate(link, client, request, token);
            }

            private void finishPairing(Pairing pending, String fingerprint, String token) throws IOException {
                if (!pending.equals(pairing.get()) || !foreground.get()) throw new IOException("Cancelled");
                prefs.edit().putString("pin", fingerprint).putString(TOKEN, token).apply();
                pairing.set(null);
                invitation.set("");
            }

            private void request(PeerChannel link, String token, Pairing pending) throws IOException {
                link.send(token.isEmpty() ? REQUEST + pending.qr : token);
            }

            private void authenticate(PeerChannel link, boolean client, String request, String token) throws IOException {
                if (client) {
                    if (!"ready".equals(request)) throw new IOException("Device unpaired");
                } else {
                    if (!token.equals(request)) throw new IOException("Untrusted device");
                    link.send("ready");
                }
            }

            private void validate(Pairing pending, String request) throws IOException {
                if (!REQUEST.equals(request) && !(REQUEST + pending.qr).equals(request)) throw new IOException("Invalid invitation");
            }

            private String authorize(PeerChannel link, Pairing pending, boolean client, String request) throws IOException {
                if (!client) {
                    validate(pending,request);
                    link.send(PAIR_COMMAND);
                } else if (!PAIR_COMMAND.equals(request)) throw new IOException("Not pairing");
                boolean manual = client ? pending.qr.isEmpty() : REQUEST.equals(request);
                if (manual) pending.compare(link, client);
                if (client) return link.in.readUTF();
                String issued = Pairing.secret();
                link.send(issued);
                return issued;
            }

        }

        void disconnect() {
            try {
                java.util.Optional<Socket> socket = java.util.Optional.ofNullable(active.get());
                if (socket.isPresent()) socket.get().close();
            } catch (IOException failure) { Platform.debug("Minnow", failure.toString()); }
        }

        void stop() {
            try {
                if (listener.get() != null) listener.get().close();
                if (multicast.get() != null) multicast.get().close();
            } catch (IOException failure) { Platform.debug("Minnow", failure.toString()); }
        }
    }
}
