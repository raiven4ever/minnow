package io.github.raiven4ever.minnow.session;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.*;

final class Pairing {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final CompletableFuture<Boolean> confirmed = new CompletableFuture<>();
    private final java.util.concurrent.atomic.AtomicReference<String> digits = new java.util.concurrent.atomic.AtomicReference<>("");
    final String qr;
    private final long deadline = Platform.millis() + 120000;

    Pairing(String qr) { this.qr = qr; }

    static String secret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return String.format(Locale.ROOT, "%064x", new java.math.BigInteger(1,bytes));
    }

    boolean active() { return Platform.millis() < deadline && !confirmed.isCompletedExceptionally(); }
    String code() { return digits.get(); }
    void confirm() { if (!code().isEmpty()) confirmed.complete(true); }
    void cancel() { confirmed.cancel(false); }

    // Commit before seeing the other device's nonce, then bind both nonces to the TLS identity.
    void compare(PeerChannel link, boolean client) throws IOException {
        String mine = secret();
        link.send(SyncRecord.hash(mine));
        String commitment = link.in.readUTF();
        link.send(mine);
        String other = link.in.readUTF();
        if (!SyncRecord.hash(other).equals(commitment)) throw new IOException("Pairing changed");
        String digest = SyncRecord.hash(link.pin + (client ? mine + other : other + mine));
        digits.set(String.format(Locale.ROOT, "%06d", Long.parseLong(digest.substring(0,12),16) % 1000000));
        link.waitForOwner();
        awaitConfirmation();
        link.send("confirmed");
        if (!"confirmed".equals(link.in.readUTF())) throw new IOException("Not confirmed");
    }

    private void awaitConfirmation() throws IOException {
        try {
            if (!confirmed.get(60, TimeUnit.SECONDS) || !active()) throw new IOException("Expired");
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IOException(failure);
        } catch (ExecutionException | TimeoutException | CancellationException failure) {
            throw new IOException(failure);
        }
    }
}
