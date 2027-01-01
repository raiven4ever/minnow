package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.*;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.engine.Stockfish;
import io.github.raiven4ever.minnow.training.Survival;
import java.io.IOException;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.concurrent.ThreadLocalRandom;

final class GamePractice {
    record Candidate(long id, String date, String side, long recent) {}
    record Choice(Chess board, boolean white) {}
    private static final String ORIGINAL = "ORIGINAL";
    private final Store store;
    private final Engines engines;
    private final Database db;
    private final Random random = ThreadLocalRandom.current();

    GamePractice(Store store, Engines engines) {
        this.store = store;
        this.engines = engines;
        db = store.getWritableDatabase();
    }

    static Chess transition(List<Chess> boards, GamePhase target) {
        GamePhase phase = GamePhase.OPENING;
        for (Chess board : boards) {
            phase = phase.advance(board);
            if (phase == target && board.outcome() == null) return board;
            if (phase.ordinal() > target.ordinal()) break;
        }
        return null;
    }

    Survival start(GamePhase phase, Args config, BooleanSupplier available) throws IOException {
        String color = config.text("color");
        var games = GameSources.list(store, config.text("collection"), config.text("link"), phase);
        if (ORIGINAL.equals(color)) games.removeIf(game -> game.side.isEmpty());
        var filters = filters(config);
        int recent = Integer.parseInt(config.text("exclude"));
        String method = config.text("method");
        double half = "Weighted".equals(method) ? Double.parseDouble(config.text("half")) : 20;
        var skipped = GameSources.exclusions(db, phase);
        games.removeIf(game -> skipped.contains(criteria(game, color, filters)));
        for (var game : GameOrder.order(games, recent, method, half, random)) {
            SelfPlay.require(available);
            var seat = Survival.Color.valueOf(ORIGINAL.equals(color) ? game.side : color);
            var choice = find(game, phase, seat, filters, available);
            SelfPlay.require(available);
            if (choice != null) {
                db.execSQL("INSERT OR REPLACE INTO practiced VALUES(?,?,?)", Long.toString(game.id), phase.name(), System.currentTimeMillis());
                return begin(choice, seat, phase);
            }
            db.execSQL("INSERT OR IGNORE INTO unsuitable VALUES(?,?,?)", game.id, phase.name(), criteria(game, color, filters));
        }
        throw new IllegalArgumentException("No playable game matches. Change collection, color or move classifications. Original needs a matching identity.");
    }

    private static String criteria(Candidate game, String color, Set<Evaluation.Grade> filters) {
        return game.id + ":" + (ORIGINAL.equals(color) ? game.side : color) + ":" + filters;
    }

    private Survival begin(Choice choice, Survival.Color seat, GamePhase phase) {
        return store.phases.begin(choice.board, new Survival.Practice(choice.white, seat, phase, 0));
    }

    private Set<Evaluation.Grade> filters(Args config) {
        if (!"Move classification".equals(config.text("strategy"))) return Set.of();
        if (config.flag("inherit")) return store.settings.getSurvivalGrades();
        var grades = EnumSet.noneOf(Evaluation.Grade.class);
        for (var grade : Evaluation.Grade.values()) if (config.object("grades").flag(grade.name())) grades.add(grade);
        if (grades.isEmpty()) throw new IllegalArgumentException("Select at least one classification.");
        return grades;
    }

    private Choice find(Candidate game, GamePhase phase, Survival.Color seat, Set<Evaluation.Grade> filter,
                        BooleanSupplier available) throws IOException {
        var raw = GameSources.read(db, game.id);
        var boards = new Pgn(raw).getPositions();
        boolean white = seat.choose();
        Chess first = transition(boards, phase);
        if (first == null) return null;
        if (filter.isEmpty()) return new Choice(first, white);
        var phases = GamePhase.timeline(boards);
        var indices = new ArrayList<Integer>();
        for (int i = 0; i + 1 < boards.size(); i++) {
            if (phases.get(i) == phase && (seat == Survival.Color.RANDOM || boards.get(i).isWhiteToMove() == white))
                indices.add(i);
        }
        Collections.shuffle(indices, random);
        for (int i : indices) {
            SelfPlay.require(available);
            Chess board = boards.get(i);
            if (filter.contains(grade(game.id, board, boards.get(i + 1).getLastMove(), i)))
                return choice(board);
        }
        return null;
    }

    private static Choice choice(Chess board) { return new Choice(board, board.isWhiteToMove()); }

    private Evaluation.Grade grade(long item, Chess board, Chess.Move move, int ply) throws IOException {
        String key = GameLine.pack(board) + ":" + move.uci();
        try (var rows = db.rawQuery("SELECT grade FROM classifications WHERE position=? UNION ALL "
                + "SELECT e.sourceGrade FROM exercises e JOIN games g ON e.game=g.id WHERE g.item=? "
                + "AND e.ply=? AND e.fen=? AND e.original=? AND e.sourceGrade IS NOT NULL LIMIT 1",
                new String[]{key, Long.toString(item), Integer.toString(ply), board.fen(), move.uci()})) {
            if (rows.moveToNext()) return Evaluation.Grade.valueOf(rows.getString(0));
        }
        var grade = engines.evaluate(board, move, Stockfish.Mode.IMPORT).grade();
        db.execSQL("INSERT OR REPLACE INTO classifications VALUES(?,?)", key, grade.name());
        return grade;
    }
}
