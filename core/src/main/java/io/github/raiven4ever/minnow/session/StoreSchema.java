package io.github.raiven4ever.minnow.session;

final class StoreSchema implements Database.Schema {
    static final int VERSION = 9;
    private static final int PLAYBACK = 8;
    private static final int ORIGINAL_SCHEMA = 1;
    static final int FILTER_SCHEMA = 6;
    private static final int RECALL_SCHEMA = 5;
    private static final int PRACTICE_SCHEMA = 3;
    @Override public void onCreate(Database db) {
        LibraryTraining.Schema.createTrainingTables(db);
        LibraryRows.install(db);
        PlayStore.install(db);
        LibraryTraining.Schema.installFilter(db, 0, FILTER_SCHEMA);
        SyncSchema.install(db);
        SurvivalQueue.install(db);
        ExerciseSetup.install(db);
        PoolSchema.install(db);
        Mistakes.install(db);
        PhaseSessions.install(db);
    }

    @Override public void onUpgrade(Database db, int oldVersion, int newVersion) {
        if (oldVersion == ORIGINAL_SCHEMA) LibraryRows.migrate(db);
        if (oldVersion < PRACTICE_SCHEMA && newVersion >= PRACTICE_SCHEMA) PlayStore.install(db);
        else if (oldVersion == PRACTICE_SCHEMA) PlayStore.upgradeShortcuts(db);
        if (oldVersion >= PRACTICE_SCHEMA && oldVersion < RECALL_SCHEMA && newVersion >= RECALL_SCHEMA)
            RecallStorage.upgrade(db);
        LibraryTraining.Schema.installFilter(db, oldVersion, newVersion);
        upgradePlaybackAndSync(db, oldVersion, newVersion);
    }

    private static void upgradePlaybackAndSync(Database db, int oldVersion, int newVersion) {
        if (oldVersion < PLAYBACK && newVersion >= PLAYBACK) SurvivalQueue.install(db);
        if (oldVersion < VERSION && newVersion >= VERSION) {
            ExerciseSetup.install(db);
            PoolSchema.install(db);
            Mistakes.install(db);
            PhaseSessions.install(db);
        }
        if (oldVersion < SyncSchema.VERSION && newVersion >= SyncSchema.VERSION) SyncSchema.install(db);
    }

}
