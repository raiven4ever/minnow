package io.github.raiven4ever.minnow.chess;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerIdentityTest {
    private static final String SITE = "lichess.org", EVENT = "Campus Open";
    private static final PlayerIdentity PLAYER = new PlayerIdentity("Site", SITE, "", "Smith", "Alias;Doe, John");
    private static final PlayerIdentity OTHER = new PlayerIdentity("Event", "", EVENT, "Opponent", "");

    private PlayerIdentity.Headers game(String site) {
        return PlayerIdentity.headers("[Site \"" + site + "\"] [Event \"  campus  OPEN\"]\n"
                + "[White \"Doe,   JOHN\"] [Black \"Opponent\"] [Result \"0-1\"]");
    }

    @Test public void exactHostsOnly() {
        var good = game("https://www.lichess.org/abcdef");
        String side = PlayerIdentity.identify(good, List.of(PLAYER));
        assertEquals("WHITE", side);
        assertEquals("Loss", good.resultFor(side));
        for (String site : List.of("https://badlichess.org", "https://lichess.org.evil.org",
                "https://other.org/lichess.org", "https://lichess.org@other.org"))
            assertEquals("", PlayerIdentity.identify(game(site), List.of(PLAYER)));
    }

    @Test public void specificRulesWinAndTiesAreAmbiguous() {
        var headers = game(SITE);
        assertEquals("", PlayerIdentity.identify(headers, List.of(PLAYER, OTHER)));
        var specific = new PlayerIdentity("Both", SITE, EVENT, "Opponent", "");
        assertEquals("BLACK", PlayerIdentity.identify(headers, List.of(PLAYER, specific)));
        assertEquals("", PlayerIdentity.identify(headers, List.of(new PlayerIdentity("Site", SITE, "", "Opponent", "Doe, John"))));
        var place = new PlayerIdentity("Site", "Montreal, QC CAN", "", "Doe, John", "");
        assertEquals("WHITE", PlayerIdentity.identify(game(" Montreal,   QC CAN "), List.of(place)));
    }
}
