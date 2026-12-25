package io.github.raiven4ever.minnow.session;

import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;

/** Never hold a database transaction while waiting for a peer. */
public final class SyncData {
    private final Store store;
    private final Platform platform;
    private final AtomicBoolean changed = new AtomicBoolean();
    private String cached;

    SyncData(Store store, Platform platform) {
        this.store = store;
        this.platform = platform;
    }

    public boolean consumeChanges() { return changed.getAndSet(false); }

    public String exchange(String incoming) throws IOException {
        FutureTask<String> task = new FutureTask<>(() -> transact(incoming));
        TrainingJobs.WORKER.execute(task);
        try {
            return task.get();
        } catch (ExecutionException failure) {
            throw new IOException("Could not merge chess data", failure.getCause());
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IOException(failure);
        }
    }

    private String transact(String incoming) {
        Database db = store.getWritableDatabase();
        SyncOptions preferences = new SyncOptions(platform, db);
        preferences.collect();
        if (cached != null && incoming == null &&
                DatabaseUtils.longForQuery(db, "SELECT count(*) FROM sync_dirty", null) == 0) return cached;
        boolean updated;
        String data;
        db.beginTransaction();
        try {
            Replica replica = new Replica(db);
            updated = incoming != null && replica.merge(incoming);
            data = updated ? new Replica(db).export() : replica.export();
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        if (updated) {
            preferences.publish();
            changed.set(true);
        }
        cached = data;
        return data;
    }
}
