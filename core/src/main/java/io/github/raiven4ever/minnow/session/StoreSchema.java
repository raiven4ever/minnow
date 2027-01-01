package io.github.raiven4ever.minnow.session;

final class StoreSchema implements Database.Schema {
    static final int VERSION = 10;
    private static final int PHASES = 9;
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
        installRuns(db);
        upgradeTraining(db);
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

    static void installRuns(Database db) {
        db.execSQL("CREATE TABLE phase_runs(phase TEXT PRIMARY KEY,fen TEXT,white INTEGER,color TEXT,line TEXT,"
                + "streak INTEGER,attempted TEXT,grade TEXT,accuracy REAL,recommendation TEXT)");
    }

    private static void upgradeTraining(Database db) {
        Mistakes.live(db);
        LinkCache.install(db);
        db.execSQL("CREATE TABLE player_choices(item INTEGER PRIMARY KEY,side TEXT NOT NULL)");
        db.execSQL("CREATE TRIGGER forget_choice AFTER DELETE ON library BEGIN DELETE FROM player_choices WHERE item=old.id; END");
        db.execSQL("ALTER TABLE phase_runs ADD COLUMN history TEXT");
        db.execSQL("ALTER TABLE phase_runs ADD COLUMN managed TEXT");
        db.execSQL("UPDATE phase_runs SET managed=(SELECT identity FROM phase_positions p WHERE p.fen=phase_runs.fen "
                + "AND p.phase=phase_runs.phase LIMIT 1)");
        db.execSQL("ALTER TABLE phase_positions ADD COLUMN recipe TEXT DEFAULT ''");
        db.execSQL("ALTER TABLE phase_positions ADD COLUMN history TEXT");
        db.execSQL("CREATE TABLE practiced(game TEXT, phase TEXT, played INTEGER, PRIMARY KEY(game,phase))");
        db.execSQL("CREATE TABLE unsuitable(game INTEGER,phase TEXT,criteria TEXT,PRIMARY KEY(game,phase,criteria))");
        db.execSQL("CREATE TRIGGER forget_unsuitable AFTER DELETE ON library BEGIN DELETE FROM unsuitable WHERE game=old.id; END");
        db.execSQL("CREATE TRIGGER reset_unsuitable AFTER UPDATE OF raw ON library BEGIN DELETE FROM unsuitable WHERE game=old.id; END");
        db.execSQL("CREATE TABLE classifications(position TEXT PRIMARY KEY, grade TEXT)");
    }

    private static void upgradePlaybackAndSync(Database db, int oldVersion, int newVersion) {
        if (oldVersion < PLAYBACK && newVersion >= PLAYBACK) SurvivalQueue.install(db);
        if (oldVersion < PHASES && newVersion >= PHASES) {
            ExerciseSetup.install(db);
            PoolSchema.install(db);
            Mistakes.install(db);
            installRuns(db);
        }
        if (oldVersion < VERSION && newVersion >= VERSION) upgradeTraining(db);
        if (oldVersion < SyncSchema.VERSION && newVersion >= SyncSchema.VERSION) SyncSchema.install(db);
    }

}
