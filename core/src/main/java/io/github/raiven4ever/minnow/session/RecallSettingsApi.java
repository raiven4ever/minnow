package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.training.Fsrs;
import io.github.raiven4ever.minnow.training.RecallOptions.Key;
import java.util.*;

final class RecallSettingsApi {
    RecallSettingsApi(Bindings sdk, Recall recall) {
        sdk.query("recall.settings", a -> recall.getDeck().options().edit(System.currentTimeMillis()));
        sdk.command("recall.save", a -> recall.save(values(a.object(1))));
        sdk.query("recall.field", a -> {
            Key key = Key.valueOf(a.text(1));
            return dict("label", key.label, "initial", key.initial, "choices", key.choices);
        });
        sdk.query("recall.valid", a -> values(a.object(1)).entrySet().stream()
                .allMatch(entry -> entry.getKey().error(entry.getValue()).isEmpty()));
        sdk.query("recall.error", a -> Key.valueOf(a.text(1)).error(a.text(2)));
        sdk.query("recall.weights", a -> Fsrs.DEFAULTS);
        sdk.command("recall.analyze", a -> {
            var done = sdk.deliver;
            recall.analyze(RecallLab.Task.valueOf(a.text(1).toUpperCase(Locale.ROOT)), values(a.object(2)),
                    r -> done.accept(a.n(3), dict("report", r.report(), "parameters", r.parameters())));
        });
    }

    private static Map<Key,String> values(Args a) {
        Map<Key,String> result = new java.util.concurrent.ConcurrentHashMap<>();
        for (Key key : Key.values()) result.put(key, Objects.requireNonNull(a.text(key)));
        return result;
    }
}
