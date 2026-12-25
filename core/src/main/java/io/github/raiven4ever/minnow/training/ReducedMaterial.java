package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public enum ReducedMaterial {
    PAWNS(""), QUEENS("Q"), KNIGHTS("N"), BISHOPS("B"), ROOKS("R"),
    QN("QN"), QB("QB"), QR("QR"), BN("BN"), RN("RN"), RB("RB"),
    QBN("QBN"), QRN("QRN"), QRB("QRB"), RBN("RBN");

    private final String fen;
    private final int piecesPerSide;

    ReducedMaterial(String pieces) {
        StringBuilder rank = new StringBuilder();
        int empty = 0;
        int count = 8;
        for (char piece : "RNBQKBNR".toCharArray()) {
            if (piece != 'K' && pieces.indexOf(piece) < 0) {
                empty++;
                continue;
            }
            if (empty > 0) rank.append(empty);
            empty = 0;
            rank.append(piece);
            count++;
        }
        if (empty > 0) rank.append(empty);
        piecesPerSide = count;
        String rights = pieces.contains("R") ? "KQkq" : "-";
        fen = rank.toString().toLowerCase(Locale.ROOT) + "/pppppppp/8/8/8/8/PPPPPPPP/" + rank
                + " w " + rights + " - 0 1";
    }

    public Chess start() { return Chess.parse(fen); }
    public int getPiecesPerSide() { return piecesPerSide; }

    public static ReducedMaterial weakest(Map<ReducedMaterial, Rating> ratings, Random random) {
        Comparator<ReducedMaterial> order = Comparator
                .comparingDouble((ReducedMaterial key) -> ratings.get(key).points())
                .thenComparingInt(ReducedMaterial::getPiecesPerSide);
        List<ReducedMaterial> tied = new ArrayList<>();
        for (ReducedMaterial key : ratings.keySet()) {
            int comparison = tied.isEmpty() ? -1 : order.compare(key, tied.get(0));
            if (comparison < 0) tied.clear();
            if (comparison <= 0) tied.add(key);
        }
        if (tied.isEmpty()) throw new IllegalArgumentException("No material ratings");
        return tied.get(random.nextInt(tied.size()));
    }
}
