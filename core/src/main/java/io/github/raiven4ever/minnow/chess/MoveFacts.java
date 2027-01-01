package io.github.raiven4ever.minnow.chess;

import java.util.*;
import static io.github.raiven4ever.minnow.chess.Chess.square;

/** Local facts describe the actual position. Material forecasts always name the line they refer to. */
public record MoveFacts(String action, String tactic, long mask, boolean check, boolean mate,
                        int offered, boolean retreat, boolean recapture, String opening) {
    private static final int FORK_TARGETS = 2, MINOR = 3, WIDTH = 8, SQUARES = 64;
    public List<Integer> targets() {
        List<Integer> squares = new ArrayList<>();
        for (long bits = mask; bits != 0; bits &= bits - 1) squares.add(Long.numberOfTrailingZeros(bits));
        return squares;
    }

    private static final String PIECES = "PNBRQK";
    private static final List<String> NAMES = List.of("pawn", "knight", "bishop", "rook", "queen", "king");

    static String name(char piece) {
        return NAMES.get(PIECES.indexOf(Character.toUpperCase(piece)));
    }

    static int value(char piece) {
        return switch (Character.toUpperCase(piece)) {
            case 'P' -> 1;
            case 'N', 'B' -> 3;
            case 'R' -> 5;
            case 'Q' -> 9;
            default -> 0;
        };
    }

    public static int material(Chess board, boolean white) {
        int total = 0;
        for (int i = 0; i < 64; i++) {
            char piece = board.board.charAt(i);
            total += value(piece) * (Character.isUpperCase(piece) == white ? 1 : -1);
        }
        return total;
    }

    public static MoveFacts inspect(Chess root, Chess.Move move) {
        if (!root.legal().contains(move)) throw new IllegalArgumentException("Illegal move");
        Chess after = root.play(move);
        boolean check = after.check(after.white);
        List<Chess.Move> replies = after.legal();
        boolean mate = check && replies.isEmpty();
        boolean pawn = Character.toUpperCase(root.board.charAt(move.from())) == 'P';
        char taken = root.board.charAt(move.to());
        boolean capture = taken != Chess.EMPTY && Character.isUpperCase(taken) != root.white;
        boolean recapture = capture && root.last != null && root.last.to() == move.to();
        boolean retreat = root.white ? move.to() / 8 > move.from() / 8 : move.to() / 8 < move.from() / 8;
        String verb = action(root, move, capture, pawn, taken);
        Motif motif = replies.isEmpty()
                ? new Motif(mate ? "delivers checkmate" : "ends the game in stalemate", mate ? "Mate" : "", 0)
                : motif(after, move, verb, check);
        int offer = offer(root, move, after, replies);
        return new MoveFacts(motif.text, motif.kind, motif.mask, check, mate, offer, retreat, recapture, Openings.at(after));
    }

    public static String capture(Chess board, Chess.Move move) {
        char victim = board.board.charAt(move.to());
        return victim == Chess.EMPTY ? "captures a pawn en passant" : "takes " + target(board, move.to());
    }

    private static String action(Chess root, Chess.Move move, boolean capture, boolean pawn, char taken) {
        if (move.promotion() != Chess.EMPTY) return "promotes to a " + name(move.promotion());
        if (capture) return "takes the " + name(taken) + " on " + square(move.to());
        if (pawn && move.from() % WIDTH != move.to() % WIDTH) return "captures a pawn en passant";
        String san = root.san(move);
        if (san.startsWith("O-O")) return san.startsWith("O-O-O") ? "castles queenside" : "castles kingside";
        if (root.check(root.white)) return "gets out of check";
        return PositionChanges.describe(root, move);
    }

    private record Motif(String text, String kind, long mask) {}

    private static long attacks(Chess after, int from) {
        long mask = 0;
        var geometry = new MoveGenerator(after);
        for (int i = 0; i < SQUARES; i++) {
            char p = after.board.charAt(i);
            if (Character.isUpperCase(p) == after.white && (value(p) >= MINOR || Character.toUpperCase(p) == 'K')
                    && geometry.attacks(from, i)) mask |= 1L << i;
        }
        return mask;
    }

    private static Motif motif(Chess after, Chess.Move move, String action, boolean check) {
        long mask = attacks(after, move.to());
        int victim = Long.numberOfTrailingZeros(mask);
        int king = after.board.indexOf(after.white ? 'K' : 'k');
        if (Long.bitCount(mask) >= FORK_TARGETS) {
            int other = Long.numberOfTrailingZeros(mask & (mask - 1));
            return new Motif("attacks " + target(after, victim) + " and " + target(after, other), "Fork", mask);
        }
        if (check) {
            int behind = PositionChanges.skewer(after, move.to(), king);
            if (behind >= 0)
                return new Motif("skewers the king and " + target(after, behind), "Skewer", mask | (1L << behind));
            if ((mask & (1L << king)) == 0 && !action.startsWith("castles"))
                return new Motif(action + " with discovered check", "Discovered check", mask);
            return new Motif(action + " with check", "Check", mask);
        }
        if (mask == 0) return new Motif(action, "", 0);
        if (pins(after, move.to(), victim, king))
            return new Motif("pins " + target(after, victim) + " to the king", "Pin", mask | (1L << king));
        return new Motif(action + " and attacks " + target(after, victim), "Attack", mask);
    }

    static String target(Chess board, int i) { return "the " + name(board.board.charAt(i)) + " on " + square(i); }

    private static boolean pins(Chess after, int from, int victim, int king) {
        if ("BRQ".indexOf(Character.toUpperCase(after.board.charAt(from))) < 0) return false;
        int step = Integer.compare(victim / 8, from / 8) * 8 + Integer.compare(victim % 8, from % 8);
        for (int at = victim + step; at >= 0 && at < SQUARES && Math.abs(at % WIDTH - (at - step) % WIDTH) <= 1; at += step) {
            if (after.board.charAt(at) != Chess.EMPTY) return at == king;
        }
        return false;
    }

    // Only credit a new legal capture of the moved piece, net of immediate recaptures.
    private static int offer(Chess root, Chess.Move move, Chess after, List<Chess.Move> replies) {
        if (value(after.board.charAt(move.to())) < MINOR) return 0;
        int start = material(root, root.white), loss = 0;
        for (Chess.Move reply : replies) {
            if (reply.to() != move.to()) continue;
            Chess accepted = after.play(reply);
            int balance = material(accepted, root.white);
            for (Chess.Move take : accepted.legal()) {
                if (take.to() == move.to()) balance = Math.max(balance, material(accepted.play(take), root.white));
            }
            loss = Math.max(loss, start - balance);
        }
        return loss;
    }
}
