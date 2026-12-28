package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;

public record Match(String skill, String title, String start, String moves, Bot bot, boolean white,
                    boolean rated, Rating before, Chess board) {
    public Match refresh(Bot profile) {
        if (rated || profile == null || !profile.id().equals(bot.id()) || board.isRandom() && profile.maia()) return this;
        return new Match(skill, title, start, moves, profile, white, false, before, board);
    }

    public Match advance(Chess.Move move) {
        return new Match(skill, title, start, (moves + " " + move.uci()).trim(), bot, white, rated,
                before, board.play(move));
    }

    public String notation() { return new AnalysisSession(board).notation(); }

    public java.util.List<Integer> castles(int selected) {
        java.util.List<Integer> targets = new java.util.ArrayList<>();
        if (!board.isRandom() || selected < 0 || board.getBoard().charAt(selected) != (white ? 'K' : 'k')) return targets;
        for (Chess.Move move : board.legal())
            if (move.from() == selected && board.getBoard().charAt(move.to()) == (white ? 'R' : 'r')) targets.add(move.to());
        return targets;
    }

    public String castleHint(int square) {
        int base = white ? 56 : 0;
        int king = board.getBoard().indexOf(white ? 'K' : 'k');
        int end = base + (square > king ? 6 : 2);
        int rook = base + (square > king ? 5 : 3);
        return "With " + Chess.square(square) + ", the king " + (end == king ? "stays on " : "moves to ")
                + Chess.square(end) + ". The rook " + (rook == square ? "stays on " : "moves to ") + Chess.square(rook) + ".";
    }

    public boolean myTurn() { return white == board.isWhiteToMove(); }

    public Rating finish(boolean resign) {
        if (!rated || bot.estimate() == null) return before;
        Rating.Result result = resign || myTurn() ? Rating.Result.LOSS : Rating.Result.WIN;
        if (!resign && board.outcome().startsWith("Draw")) result = Rating.Result.DRAW;
        return before.after(bot.estimate(), result);
    }
}
