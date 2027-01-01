package io.github.raiven4ever.minnow.session;

public final class VisualSeed {
    private VisualSeed() {}

    public static void populate(Platform host) {
        populate(host, "");
    }

    public static void populate(Platform host, String scenario) {
        if (scenario.startsWith("coach")) {
            var bots = new Bots(host);
            var engine = io.github.raiven4ever.minnow.training.Bot.configured("review", "Stockfish",
                    io.github.raiven4ever.minnow.training.Bot.Engine.STOCKFISH, 20,
                    io.github.raiven4ever.minnow.engine.SearchLimit.Kind.DEPTH, 8, 1, 16);
            bots.save(engine);
            bots.select(Bots.Use.ANALYST, engine.id());
        }
        SettingsCheck.seedCards(host);
        SettingsCheck.seedQueue(host);
        try (var store = new Store(host)) {
            var db = store.getWritableDatabase();
            var library = new Library(store);
            if (scenario.startsWith("promotion")) {
                library.add(false, "7k/P7/8/8/8/8/7p/4K3 w - - 0 1", "Promotion practice", "", 0);
            }
            if (scenario.startsWith("fullTrash")) {
                var removed = new java.util.ArrayList<Long>();
                for (int index = 1; index <= 20; index++) {
                    removed.add(library.add(true, "[Event \"Round " + index + "\"]\n[White \"Robin " + index
                        + "\"]\n[Black \"Alex\"]\n\n1. e4 e5 *", "", "", 0));
                }
                library.trash(removed);
            }
            db.execSQL("INSERT INTO links(name,kind,address,branch,folder,recursive,hours,status) VALUES('Club archives','Directory','Weekly tournament games','','',1,0,'Up to date')");
            db.execSQL("INSERT INTO collections VALUES('Saturday rapid')");
            String[] moves = {"e4 e5 2. Nf3 Nc6 3. Bb5 a6", "d4 d5 2. c4 e6", "c4 e5 2. Nc3 Nf6", "e4 c5 2. Nf3 d6", "Nf3 d5 2. g3 g6"};
            if (scenario.startsWith("coachOpera")) {
                moves[4] = "e4 e5 2.Nf3 d6 3.d4 Bg4 4.dxe5 Bxf3 5.Qxf3 dxe5 6.Bc4 Nf6 7.Qb3 Qe7 "
                        + "8.Nc3 c6 9.Bg5 b5 10.Nxb5 cxb5 11.Bxb5+ Nbd7 12.O-O-O Rd8 13.Rxd7 Rxd7 "
                        + "14.Rd1 Qe6 15.Bxd7+ Nxd7 16.Qb8+ Nxb8 17.Rd8#";
            }
            if (scenario.startsWith("linkedPage")) {
                for (int i = 1; i <= 50; i++) {
                    String game = "[Date \"2026.12.31\"]\n[White \"Alex Chen\"]\n[Black \"Robin " + i + "\"]\n\n1. e4 e5 *";
                    var row = LinkCache.Row.parse("club.pgn", game);
                    db.execSQL("INSERT INTO link_games(link,uid,path,raw,title,fen,moves,stamp) VALUES(1,?,?,?,?,?,?,?)",
                        row.uid(), row.path(), game, row.title(), row.fen(), row.moves(), row.stamp());
                }
            }
            for (int i = 0; i < moves.length; i++) {
                String game = "[Event \"Saturday rapid\"]\n[Site \"Montreal, QC CAN\"]\n[Date \"2026.11.2" + i
                    + "\"]\n[White \"Alex Chen\"]\n[Black \"" + (i == 4 ? "Alexandra Fernández-Wojciechowska" : "Sam Roy")
                    + "\"]\n[Result \"1-0\"]\n\n1. " + moves[i] + " 1-0";
                library.add(true, game, "", "Saturday rapid", 0);
                var r = LinkCache.Row.parse("club.pgn", game);
                db.execSQL("INSERT INTO link_games(link,uid,path,raw,title,fen,moves,stamp) VALUES(1,?,?,?,?,?,?,?)",
                    r.uid(), r.path(), game, r.title(), r.fen(), r.moves(), r.stamp());
            }
        }
    }
}
