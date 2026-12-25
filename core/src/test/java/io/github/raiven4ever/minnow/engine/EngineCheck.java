package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import java.util.HashSet;

public class EngineCheck {
    public static void main(String[] args) throws Exception {
        Chess game = new Chess();
        HashSet<String> replies = new HashSet<>();
        try (Maia maia = new Maia(args[1]); Stockfish engine = new Stockfish(args[0])) {
            for (String token : new String[]{"f3", "e5", "g4", "Qh4#"}) {
                Chess.Move move = game.resolve(token);
                long start = System.nanoTime();
                Evaluation e = engine.evaluate(game, move, Stockfish.Mode.SURVIVAL);
                System.out.println(token + " " + e + " " + (System.nanoTime() - start)/1000000 + "ms");
                if (token.equals("g4") && e.grade() != Evaluation.Grade.Blunder) throw new AssertionError();
                if (token.equals("Qh4#") && e.grade() != Evaluation.Grade.Best) throw new AssertionError();
                replies.clear();
                start = System.nanoTime();
                for (int i = 0; i < 10; i++) replies.add(game.san(maia.reply(game)));
                System.out.println("Maia " + replies + " " + (System.nanoTime() - start)/10000000 + "ms/reply");
                game = game.play(move);
            }
        }
    }
}
