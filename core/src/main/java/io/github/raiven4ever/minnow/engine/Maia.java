package io.github.raiven4ever.minnow.engine;

import ai.onnxruntime.*;
import io.github.raiven4ever.minnow.chess.Chess;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.Random;
import java.util.SortedMap;
import java.util.TreeMap;

// Maia 3 5M. Mirrors CSSLab/maia3 1e13597, history enabled, temperature=1, top_p=1.
public final class Maia implements AutoCloseable {
    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final Random random = new Random();

    public Maia(String model) throws OrtException {
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2);
            session = env.createSession(model, options);
        }
    }

    static float[] encode(Chess current) {
        float[] tokens = new float[64 * 96];
        for (int slot = 7; slot >= 0; slot--) {
            String channels = current.isWhiteToMove() ? "PNBRQKpnbrqk" : "pnbrqkPNBRQK";
            for (int i = 0; i < 64; i++) {
                int piece = channels.indexOf(current.getBoard().charAt(i));
                int square = current.isWhiteToMove() ? i ^ 56 : i;
                if (piece >= 0) tokens[square * 96 + slot * 12 + piece] = 1;
            }
            if (current.getPrevious() != null) current = current.getPrevious();
        }
        return tokens;
    }

    static int index(Chess.Move move, boolean white) {
        int mirror = white ? 56 : 0;
        if (move.promotion() == Chess.EMPTY) return (move.from() ^ mirror) * 64 + (move.to() ^ mirror);
        return 4096 + 32 * (move.from() % 8) + 4 * (move.to() % 8)
                + "qrbn".indexOf(Character.toLowerCase(move.promotion()));
    }

    private float[] policy(Chess c, int selfRating, int opponentRating) throws OrtException {
        try (OnnxTensor tokens = OnnxTensor.createTensor(env, FloatBuffer.wrap(encode(c)), new long[]{1,64,96});
             OnnxTensor self = OnnxTensor.createTensor(env, new long[]{selfRating});
             OnnxTensor opponent = OnnxTensor.createTensor(env, new long[]{opponentRating})) {
            SortedMap<String, OnnxTensor> inputs = new TreeMap<>();
            inputs.put("tokens", tokens);
            inputs.put("self_elo", self);
            inputs.put("oppo_elo", opponent);
            try (OrtSession.Result result = session.run(inputs)) {
                return ((float[][]) result.get("logits_move").get().getValue())[0];
            }
        }
    }

    public List<Chess.Move> predict(Chess c) throws OrtException {
        return ranked(c, policy(c, 1600, 2000));
    }

    static List<Chess.Move> ranked(Chess c, float[] logits) {
        List<Chess.Move> moves = c.legal();
        // Softmax preserves logit ordering.
        moves.sort((a, b) -> Float.compare(logits[index(b, c.isWhiteToMove())], logits[index(a, c.isWhiteToMove())]));
        return moves;
    }

    public Chess.Move reply(Chess c) throws OrtException { return reply(c, 2000, 1); }

    public Chess.Move reply(Chess c, int rating, double temperature) throws OrtException {
        float[] logits = policy(c, rating, rating);
        List<Chess.Move> legal = c.legal();
        double max = Double.NEGATIVE_INFINITY;
        for (Chess.Move move : legal) max = Math.max(max, logits[index(move, c.isWhiteToMove())]);
        double total = 0;
        double[] cumulative = new double[legal.size()];
        for (int i = 0; i < legal.size(); i++) {
            total += Math.exp((logits[index(legal.get(i), c.isWhiteToMove())] - max) / temperature);
            cumulative[i] = total;
        }
        double draw = random.nextDouble() * total;
        for (int i = 0; i < legal.size(); i++)
            if (draw < cumulative[i]) return legal.get(i);
        throw new IllegalStateException("Maia returned no legal move");
    }

    @Override public void close() throws OrtException { session.close(); }
}
