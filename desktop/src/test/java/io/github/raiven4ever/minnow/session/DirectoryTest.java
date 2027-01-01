package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.desktop.Windows;
import java.nio.file.*;
import java.util.concurrent.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class DirectoryTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    @Test public void refreshAcrossRestartAndUnavailableSource() throws Exception {
        Path folder = temp.newFolder().toPath();
        Path source = Files.createDirectory(folder.resolve("season")).resolve("games.PGN");
        String game = "[White \"A\"]\n[Black \"B\"]\n[Link \"one\"]\n\n1. e4 e5 1-0";
        String batch = game + "\n\n" + game.replace("one", "two").replace("e4", "d4");
        Files.writeString(source, batch);
        var host = new Windows(temp.newFolder().toPath(), Path.of("."));
        try {
            assertTrue(host.directory().files(folder.toString(), false).isEmpty());
            long id;
            try (var store = new Store(host)) {
                var db = store.getWritableDatabase();
                id = db.insertRow("INSERT INTO links(name,kind,address,branch,folder,recursive) "
                        + "VALUES('Games','Directory',?,'','',1)", folder.toString());
                var job = new LinkRefresh(host, store);
                job.start(id);
                job.cancel();
                refresh(job, id);
                assertEquals(2, visible(db));
                db.execSQL("UPDATE link_games SET hidden=1 WHERE uid='one'");
            }
            assertEquals(batch, Files.readString(source));
            try (var store = new Store(host)) {
                var db = store.getWritableDatabase();
                var job = new LinkRefresh(host, store);
                assertEquals(1, visible(db));
                Files.writeString(source, batch.replace("e4", "c4") + "\n\n" + game.replace("one", "three"));
                refresh(job, id);
                assertEquals(2, visible(db));
                assertEquals(1, DatabaseUtils.longForQuery(db, "SELECT count(*) FROM link_games WHERE hidden=1 AND raw LIKE '%c4%'", null));
                db.execSQL("UPDATE links SET address=? WHERE id=?", folder.resolve("offline").toString(), id);
                refresh(job, id);
                assertTrue(DatabaseUtils.stringForQuery(db, "SELECT status FROM links", null).contains("Cached games retained"));
                assertEquals(2, visible(db));
                LinkCache.clear(db, id, true);
                assertTrue(Files.readString(source).contains("three"));
            }
        } finally {
            host.shutdown();
        }
    }

    private static long visible(Database db) {
        return DatabaseUtils.longForQuery(db, "SELECT count(*) FROM link_games WHERE hidden=0 AND present=1", null);
    }

    private static void refresh(LinkRefresh job, long id) throws InterruptedException {
        job.start(id);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (job.current() != 0 && System.nanoTime() < deadline) TimeUnit.MILLISECONDS.sleep(10);
        assertEquals(0, job.current());
    }
}
