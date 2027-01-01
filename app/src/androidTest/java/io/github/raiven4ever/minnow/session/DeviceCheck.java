package io.github.raiven4ever.minnow.session;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import io.github.raiven4ever.minnow.android.Mobile;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.*;
import java.io.IOException;

/** Opt-in test with a disposable Windows host. Never pairs the production profile. */
final class DeviceCheck {
    private DeviceCheck() {}

    static void run(Instrumentation runner, String invitation) {
        Bundle result = new Bundle();
        Mobile mobile = new Mobile(runner.getTargetContext(), "sync_test_");
        try (Store store = new Store(mobile, null);
             PeerSync client = new PeerSync(mobile, new SyncData(store, mobile), null, ignored -> {})) {
            client.revoke();
            PlayStore games = new PlayStore(store, () -> true);
            Chess board = Chess.parse("4k3/pppppppp/8/8/8/8/PPPPPPPP/4K3 w - - 0 1");
            Bot bot = Bot.parse("maia3-5m-800-t200-p100|M800 t2 p1|800|2.0|-112.34|0");
            Match start = new Match("pawns", "Kings and pawns", board.fen(), "", bot, true, true, Rating.seed(null), board);
            games.begin(start);
            games.commit(start, start.advance(board.resolve("e4")), false);
            DeckStore deck = new DeckStore(store);
            SettingsCheck.enroll(deck, "test", board.fen(), true, 0);
            deck.grade(deck.load().cards().get(0), Schedule.Grade.GOOD, 4, 234);
            client.setForeground(true);
            client.pair(invitation);
            verify(store, client);
            client.revoke();
            result.putString("sync", "Android to Windows and back, one rating and one Recall review");
            runner.finish(Activity.RESULT_OK, result);
        } catch (IllegalStateException | IllegalArgumentException | IOException failure) {
            result.putString("failure", failure.toString());
            runner.finish(Activity.RESULT_CANCELED, result);
        }
    }

    private static void verify(Store store, PeerSync client) throws IOException {
        long deadline = Platform.millis() + 45000;
        long first = 0;
        while (Platform.millis() < deadline) {
            long now = client.status().last();
            if (first == 0) first = now;
            if (first > 0 && now > first && completed(store)) return;
            android.os.SystemClock.sleep(200);
        }
        throw new IOException("No completed game. " + client.status().message());
    }

    private static boolean completed(Store store) {
        PlayStore games = new PlayStore(store, () -> true);
        return !games.resume().isPresent() && games.ratings().get("pawns").games() == 1
                && new Library(store).load().items().size() == 1 && new DeckStore(store).load().events().size() == 1;
    }
}
