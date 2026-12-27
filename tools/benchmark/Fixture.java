package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.desktop.Windows;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import java.nio.file.Path;

/** Runs only with the archived release class path. Both hosts receive copies of this closed database. */
public class Fixture {
    public static void main(String[] args) throws Exception {
        Path folder = Path.of(args[0]);
        Windows platform = new Windows(folder, folder);
        int count = Integer.parseInt(args[1]);
        try (var store = new Store(platform)) {
            store.transaction(db -> {
                for (int n = 1; n <= count; n++) {
                    String pgn = "[White \"Fixture " + n + "\"]\n[Black \"Training\"]\n[Result \"*\"]\n\n1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 *";
                    LibraryRows.insert(db, LibraryEntry.parse(true, pgn), "Fixture " + n);
                }
                db.execSQL("UPDATE library SET uid=printf('%032x',id)");
                db.execSQL("UPDATE sync_dirty SET stamp=1700000000000");
            });
        } finally {
            platform.shutdown();
        }
    }
}
