package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.desktop.ComputerIdentity;
import io.github.raiven4ever.minnow.desktop.Windows;
import io.github.raiven4ever.minnow.training.Match;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Temporary profile for the Android instrumentation round trip. */
public final class DeviceHost {
    private DeviceHost() {}

    public static void main(String[] args) throws Exception {
        Path folder = Files.createTempDirectory(Path.of("desktop/build"), "phone-");
        Windows windows = new Windows(folder, folder);
        CountDownLatch connected = new CountDownLatch(1);
        try (Store store = new Store(windows);
             PeerSync host = new PeerSync(windows, new SyncData(store, windows), ComputerIdentity.load(windows),
                     ignored -> connected.countDown())) {
            host.setForeground(true);
            host.pair("");
            for (int i = 0; i < 100 && host.status().qr().isEmpty(); i++) Thread.sleep(100);
            if (host.status().qr().isEmpty()) throw new AssertionError(host.status().message());
            Files.writeString(Path.of(args[0]), host.status().qr().replaceFirst("minnow1:[^:]+:", "minnow1:127.0.0.1:"));
            if (!connected.await(60, TimeUnit.SECONDS)) throw new AssertionError(host.status().message());
            long first = host.status().last();
            PlayStore games = new PlayStore(store, () -> true);
            Match game = games.resume().orElseThrow();
            if (!game.moves().equals("e2e4") || !game.white() || !game.rated() || !game.title().equals("Kings and pawns")
                    || !game.bot().name().equals("M800 t2 p1") || new DeckStore(store).load().events().size() != 1)
                throw new AssertionError("Incomplete game or training history");
            Match after = game.advance(game.board().resolve("e5"));
            games.commit(game, after, false);
            games.commit(after, after, true);
            for (int i = 0; i < 300 && host.status().last() == first; i++) Thread.sleep(100);
            if (host.status().last() == first || games.ratings().get("pawns").games() != 1)
                throw new AssertionError("Missing final synchronization");
            System.out.println("Windows resumed e4, played e5 and finished once.");
        } finally {
            windows.shutdown();
        }
        System.exit(0);
    }
}
