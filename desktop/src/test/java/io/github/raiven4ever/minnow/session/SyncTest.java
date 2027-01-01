package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.desktop.Windows;
import io.github.raiven4ever.minnow.training.*;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class SyncTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();
    private record Peer(Windows platform, Store store, SyncData sync) implements AutoCloseable {
        void send(Peer target) throws IOException {
            String reply = target.sync.exchange(sync.exchange(null));
            sync.exchange(reply);
        }
        @Override public void close() { store.close(); platform.shutdown(); }
    }

    private Peer peer() throws IOException {
        Windows platform = new Windows(temp.newFolder().toPath(), Path.of("."));
        Store store = new Store(platform);
        return new Peer(platform, store, new SyncData(store, platform));
    }

    @Test public void independentItemsAndCards() throws IOException {
        try (Peer first = peer(); Peer second = peer()) {
            String fen = new Chess().fen();
            Library a = new Library(first.store);
            Library b = new Library(second.store);
            long item = a.add(false, fen, "A", "White", 0);
            assertEquals(item, b.add(false, fen, "B", "Black", 0));
            DeckStore deck = new DeckStore(first.store);
            SettingsCheck.enroll(deck, "card", fen, true, item);
            deck.grade(deck.load().cards().get(0), Schedule.Grade.GOOD, 1, 50);
            first.send(second);
            second.send(first);
            assertEquals(2, a.load().items().size());
            assertEquals(2, b.load().items().size());
            DeckStore other = new DeckStore(second.store);
            assertEquals(1, other.load().events().size());
            other.change(other.load().cards().get(0).id(), true);
            second.send(first);
            assertTrue(deck.load().cards().isEmpty());
            assertTrue(deck.load().events().isEmpty());
        }
    }

    private static Match begin(PlayStore games) {
        Chess board = Chess.parse("4k3/pppppppp/8/8/8/8/PPPPPPPP/4K3 w - - 0 1");
        Match match = new Match("pawns", "Kings and pawns", board.fen(), "",
                Bot.parse("maia3-5m-800-t200-p100|M800 t2 p1|800|2.0|-112.34|0"), true, true, Rating.seed(null), board);
        games.begin(match);
        return match;
    }

    @Test public void pauseForkAndFinish() throws Exception {
        try (Peer phone = peer(); Peer pc = peer()) {
            PlayStore a = new PlayStore(phone.store, () -> true);
            PlayStore b = new PlayStore(pc.store, () -> true);
            Match start = begin(a);
            phone.send(pc);
            Match copy = b.resume().orElseThrow();
            assertEquals(start.bot(), copy.bot());
            assertEquals(start.white(), copy.white());
            assertEquals(start.board().fen(), copy.board().fen());
            a.commit(start, start.advance(start.board().resolve("d4")), false);
            Thread.sleep(20);
            Match later = copy.advance(copy.board().resolve("e4"));
            b.commit(copy, later, false);
            phone.send(pc);
            assertEquals(later.moves(), a.resume().orElseThrow().moves());
            b.commit(later, later, true);
            pc.send(phone);
            phone.send(pc);
            pc.send(phone);
            assertFalse(a.resume().isPresent());
            assertEquals(1, a.ratings().get("pawns").games());
            assertEquals(a.ratings(), b.ratings());
            assertEquals(2, new Library(phone.store).load().items().size());
            assertEquals(2, new Library(pc.store).load().items().size());
        }
    }
    @Test public void tlsPairAndRevoke() throws Exception {
        try (Peer phone = peer(); Peer pc = peer();
             PeerSync server = new PeerSync(pc.platform, pc.sync,
                     io.github.raiven4ever.minnow.desktop.ComputerIdentity.load(pc.platform), changed -> {});
             PeerSync client = new PeerSync(phone.platform, phone.sync, null, changed -> {})) {
            server.setForeground(true);
            client.setForeground(true);
            server.pair("");
            await(() -> !server.status().qr().isEmpty());
            begin(new PlayStore(phone.store, () -> true));
            client.pair(server.status().qr().replaceFirst("minnow1:[^:]+:", "minnow1:127.0.0.1:"));
            await(() -> client.status().last() > 0 && server.status().last() > 0);
            assertTrue(new PlayStore(pc.store, () -> true).resume().isPresent());
            server.revoke();
            assertFalse(server.status().paired());
            long before = client.status().last();
            client.syncNow();
            await(() -> client.status().message().startsWith("Waiting"));
            assertEquals(before, client.status().last());
            client.revoke();
            assertFalse(client.status().paired());
        }
    }

    @Test public void manualPairing() throws Exception {
        try (Peer phone = peer(); Peer pc = peer();
             PeerSync server = new PeerSync(pc.platform, pc.sync,
                     io.github.raiven4ever.minnow.desktop.ComputerIdentity.load(pc.platform), changed -> {});
             PeerSync client = new PeerSync(phone.platform, phone.sync, null, changed -> {})) {
            server.setForeground(true);
            client.setForeground(true);
            server.pair("");
            await(() -> !server.status().qr().isEmpty());
            if (System.getenv("MINNOW_DISCOVERY_TEST") == null)
                phone.platform.preferences("pairing").edit().putString("address", "127.0.0.1").apply();
            client.pair("");
            try {
                await(() -> !server.status().code().isEmpty() && !client.status().code().isEmpty());
            } catch (AssertionError failure) {
                throw new AssertionError(server.status().message() + " / " + client.status().message(), failure);
            }
            assertEquals(server.status().code(), client.status().code());
            assertEquals(6, client.status().code().length());
            client.confirm();
            assertFalse(client.status().paired());
            server.confirm();
            await(() -> server.status().last() > 0 && client.status().last() > 0);
        }
    }

    @Test public void newerAttemptAndReviewWinWithoutDuplicatingHistory() throws Exception {
        try (Peer phone = peer(); Peer pc = peer()) {
            String fen = new Chess().fen();
            long id = new Library(phone.store).add(false, fen, "Puzzle", "A", 0);
            phone.store.training.resumeItem(id, true);
            DeckStore a = new DeckStore(phone.store);
            DeckStore b = new DeckStore(pc.store);
            SettingsCheck.enroll(a, "one", fen, true, id);
            phone.send(pc);
            phone.store.getWritableDatabase().execSQL("UPDATE exercises SET outcome='Target reached'");
            a.grade(a.load().cards().get(0), Schedule.Grade.GOOD, 1, 400);
            Thread.sleep(25);
            pc.store.getWritableDatabase().execSQL("UPDATE exercises SET streak=2");
            b.grade(b.load().cards().get(0), Schedule.Grade.AGAIN, 2, 700);
            pc.send(phone);
            phone.send(pc);
            assertEquals(2, phone.store.resume().streak());
            assertEquals(1, a.load().events().size());
            assertEquals(b.load().cards().get(0).schedule(), a.load().cards().get(0).schedule());
            assertEquals(pc.sync.exchange(null), phone.sync.exchange(null));
        }
    }

    @Test public void incompleteTransferChangesNothing() throws Exception {
        try (Peer phone = peer(); Peer pc = peer()) {
            begin(new PlayStore(phone.store, () -> true));
            String full = phone.sync.exchange(null);
            assertThrows(IOException.class, () -> pc.sync.exchange(full.substring(0, full.length() / 2)));
            assertFalse(new PlayStore(pc.store, () -> true).resume().isPresent());
            phone.send(pc);
            assertTrue(new PlayStore(pc.store, () -> true).resume().isPresent());
        }
    }

    @Test public void finishedLineCannotScoreAgainstNewerPause() throws Exception {
        try (Peer a = peer(); Peer b = peer()) {
            PlayStore one = new PlayStore(a.store, () -> true);
            PlayStore two = new PlayStore(b.store, () -> true);
            Match early = begin(one);
            a.send(b);
            one.commit(early, early, true);
            Thread.sleep(25);
            Match later = two.resume().orElseThrow();
            two.commit(later, later.advance(later.board().resolve("d4")), false);
            a.send(b);
            b.send(a);
            assertEquals(0, one.ratings().get("pawns").games());
            assertEquals(0, two.ratings().get("pawns").games());
            assertEquals("d2d4", one.resume().orElseThrow().moves());
            assertEquals(1, new Library(b.store).load().items().size());
        }
    }

    private static void await(java.util.function.BooleanSupplier predicate) throws Exception {
        long deadline = System.nanoTime() + 10000000000L;
        while (!predicate.getAsBoolean() && System.nanoTime() < deadline) Thread.sleep(30);
        assertTrue(predicate.getAsBoolean());
    }
}
