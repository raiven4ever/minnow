package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.Openings;
import io.github.raiven4ever.minnow.sdk.Wire;
import java.util.Base64;
import java.util.Map;

final class CatalogApi {
    static Object read(Preferences storage, String key) {
        String value = storage.getString(key, "");
        return value.isEmpty() ? null : Wire.decode(Base64.getDecoder().decode(value));
    }

    CatalogApi(Bindings sdk, Preferences storage) {
        sdk.query("storage.read", a -> read(storage, a.text(1)));
        sdk.query("pgn.headers", a -> {
            var fields = io.github.raiven4ever.minnow.chess.PlayerIdentity.headers(a.text(1));
            var rules = io.github.raiven4ever.minnow.chess.PlayerIdentity.rules(read(storage, "identities"));
            return dict("site", fields.site(), "event", fields.event(), "white", fields.white(), "black", fields.black(),
                    "side", io.github.raiven4ever.minnow.chess.PlayerIdentity.identify(fields, rules));
        });
        sdk.command("storage.write", a -> storage.edit().putString(a.text(1),
                Base64.getEncoder().encodeToString(Wire.encode(a.fields.get("2")))).apply());
        sdk.query("openings.search", a -> {
            Map<?, ?> pins = a.fields.get("5") instanceof Map<?, ?> values ? values : Map.of();
            var page = Openings.search(a.text(1), a.text(2), a.flag(3), a.n(4), 25, pins);
            return map(page, line -> dict("eco", line.eco(), "name", line.name(), "family", line.family(),
                    "moves", line.moves(), "fen", line.fen(), "phase", line.phase().name()));
        });
    }
}
