package io.github.raiven4ever.minnow.session;

import java.util.*;

/** Wire order is also insertion order. Numeric foreign keys never cross the network. */
enum SyncTable {
    library(1, "uid,title,game,raw,fen,contentKey,deleted"),
    collections(1, "name"),
    memberships(2, "item,name"),
    sources(2, "item,raw"),
    shortcuts(4, "item,ply,opening,line,favorite,pinned"),
    games(1, "uid,item,identity,pgn,white,imported,classified"),
    exercises(2, "game,ply,fen,original,san,best,optimal,played,originalAccuracy,target,streak,line,"
            + "attempted,grade,accuracy,recommendation,outcome,sourceGrade"),
    player(1, "id,name,effective"),
    cards(1, "identity,fen,bottom,answer,suspended"),
    card_sources(2, "card,item"),
    recall_options(1, "name,value"),
    ratings(1, "skill,points,games"),
    sync_preferences(2, "name,field,value"),
    sync_match(1, "slot,token,skill,title,start,moves,bot,white,rated,points,games,ended,archive");

    static final String HISTORY = "session,grade,elapsed,review,stability,difficulty,time,due,learning,"
            + "step,relearning,introduced,interday,leech,auto_suspend";
    final List<String> fields;
    final int keys;

    SyncTable(int keys, String names) {
        fields = Collections.unmodifiableList(Arrays.asList(names.split(",")));
        this.keys = keys;
    }

    String query() {
        List<String> select = new ArrayList<>();
        for (String column : fields) {
            String reference = String.join(".", name(), column);
            String parent = parent(column);
            select.add(parent == null ? reference : "(SELECT " + ("cards".equals(parent) ? "identity" : "uid")
                    + " FROM " + parent + " WHERE id=" + reference + ")");
        }
        return "SELECT rowid," + String.join(",", select) + " FROM " + name();
    }

    String parent(String column) {
        return switch (column) {
            case "item" -> "library";
            case "card" -> "cards";
            case "game" -> this == exercises ? "games" : null;
            default -> null;
        };
    }

    Map<String,Object> local(Database db, List<String> values) {
        if (values.size() != fields.size()) throw new IllegalArgumentException("Incompatible row");
        Map<String,Object> row = Collections.synchronizedMap(new TreeMap<>());
        for (int i = 0; i < fields.size(); i++) {
            String column = fields.get(i);
            String value = values.get(i);
            String parent = parent(column);
            if (parent == null) row.put(column, value);
            else row.put(column, resolve(db, parent, value));
        }
        if (this == cards) row.put("answer", "");
        if (this == games && values.get(2) != null && values.get(2).startsWith("library:"))
            row.put("identity", "library:" + row.get("item") + ":" + "1".equals(values.get(4)));
        return row;
    }

    private static long resolve(Database db, String parent, String value) {
        String field = "cards".equals(parent) ? "identity" : "uid";
        return DatabaseUtils.longForQuery(db, "SELECT coalesce(max(id),0) FROM " + parent
                + " WHERE " + field + "=?", new String[]{value});
    }
}
