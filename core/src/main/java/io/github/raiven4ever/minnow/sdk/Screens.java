package io.github.raiven4ever.minnow.sdk;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Capabilities supplied by the two renderers. The application chooses order and content. */
public final class Screens {
    private static final Map<String, Map<String, Integer>> BINDINGS = new ConcurrentHashMap<>();
    static {
        define("home/main",
                "brand:2 play:3 shortcuts:2 recent message training:1 queues:2 favorites sync space importHint:2 import:1");
        define("home/shortcuts",
                "header:1 lastPlayed display pins space save:1");
        define("play/modes",
                "header:2 resume:1 standard:2 random:2 openings:2 custom:2 material:2 space hint:1");
        define("play/sources",
                "header:2 setup:2 sources");
        define("play/material",
                "header:1 hint:1 weakest:1 ratings:1 range");
        define("play/weakest",
                "header:1 preview name rating space reason gap opponent:2 match:1");
        define("play/line",
                "header:2 variation space preview name turn moves gap seat opponent:2 footer match:1");
        define("play/match",
                "header preview rating placement seat firstMove opponent:2 rated space start");
        define("play/game",
                "heading board castles retry:1 controls:2 promotion confirmation:2");
        define("play/result",
                "export preview result detail space rating gap saved:2 archive:4 back:1");
        define("bots/picker",
                "header:1 rating automatic:2 saved:1 bots space hint:1 gap match:1");
        define("bots/edit",
                "header:2 name:1 parameters space unrated:2 validation gap save:1");
        define("editor/setup",
                "header:2 board palette moves validation space use:1");
        define("editor/options",
                "header:2 turn:1 rights:1 notation:1");
        define("editor/use",
                "header:1 preview play:1 tools:2 save:1 replace:1");
        define("analysis/board",
                "header:2 evaluation board notation:1 moves retry:1 turn actions:3 returnHint:1 promotion");
        define("analysis/tools",
                "header:2 position:1 turn hint:1 tools open:1 sources");
        define("analysis/blocked",
                "header:1 board turn warning space back:1");
        define("analysis/settings",
                "header:1 analyst:1 players:1 link:1 hint:1");
        define("analysis/role",
                "header engines hint space apply:2");
        define("survival/session",
                "header status board grade history space navigation inspect:1 options promotion");
        define("survival/player",
                "header:1 prompt:1 remember space white black gap cancel:1");
        define("survival/progress",
                "header:1 space title:1 hint:1 player progress caption:1 gap localHint:1 cancel:1");
        define("library/browser",
                "header tabs paste contents restore");
        define("library/item",
                "header edit preview details rename");
        define("library/selection",
                "count actions trash");
        define("library/import",
                "header:2 format input metadata hint:1 save:2");
        define("library/duplicate",
                "header preview title:1 detail warning hint:1 reuse keep:1 skip:1");
        define("library/view",
                "header:1 order:1 layout:1 replay:1 sample apply:1");
        define("recall/add",
                "header:1 selected:1 orientation space notice:2 gap hint:1 create:1");
        define("recall/prepare",
                "header:1 space preview gap progress");
        define("recall/review",
                "header:2 turn timer board space answer promotion");
        define("recall/feedback",
                "result best space grade");
        define("recall/stats",
                "header:1 retention:1 time:1 space hint gap history:1");
        define("recall/history",
                "header:1 preview title events space actions");
        define("play/settings",
                "limits filter saving:1");
        define("sync/pairing",
                "status connection");
    }

    private Screens() {}

    private static void define(String name, String specification) {
        Map<String, Integer> slots = new ConcurrentHashMap<>();
        for (String slot : specification.split(" ")) {
            String[] pair = slot.split(":");
            slots.put(pair[0], pair.length == 1 ? 0 : Integer.parseInt(pair[1]));
        }
        slots.put("space", 0);
        BINDINGS.put(name, slots);
    }

    public record Part(String id, List<String> labels) {
        public Part {
            labels = Collections.unmodifiableList(new ArrayList<>(labels));
        }

        public String get(int index) { return labels.get(index); }
    }

    static Set<String> names() { return Collections.unmodifiableSet(BINDINGS.keySet()); }

    static List<Part> parse(String name, String[] tokens) {
        Map<String, Integer> allowed = BINDINGS.get(name);
        if (allowed == null || tokens.length < 3 || !"screen".equals(tokens[0]))
            throw new IllegalArgumentException("Invalid screen " + name);
        List<Part> parts = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int index = 1;
        while (index < tokens.length) {
            String id = tokens[index++];
            Integer size = allowed.get(id);
            if (size == null || !seen.add(id) || index + size >= tokens.length
                    || !size.toString().equals(tokens[index++]))
                throw new IllegalArgumentException("Invalid component or labels for " + id);
            parts.add(new Part(id, Arrays.asList(tokens).subList(index, index + size)));
            index += size;
        }
        return Collections.unmodifiableList(parts);
    }
}
