package io.github.raiven4ever.minnow.session;

public final class VisualSeed {
    private VisualSeed() {}

    public static void populate(Platform host) {
        SettingsCheck.seedCards(host);
        SettingsCheck.seedQueue(host);
        try (var store = new Store(host)) {
            var db = store.getWritableDatabase();
            var library = new Library(store);
            db.execSQL("INSERT INTO links(name,kind,address,branch,folder,recursive,hours,status) VALUES('Club archives','Directory','Weekly tournament games','','',1,0,'Up to date')");
            db.execSQL("INSERT INTO collections VALUES('Saturday rapid')");
            String[] moves = {"e4 e5 2. Nf3 Nc6 3. Bb5 a6", "d4 d5 2. c4 e6", "c4 e5 2. Nc3 Nf6", "e4 c5 2. Nf3 d6", "Nf3 d5 2. g3 g6"};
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
