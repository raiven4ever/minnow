package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.training.Rating;
import io.github.raiven4ever.minnow.training.Bot.Engine;
import io.github.raiven4ever.minnow.engine.SearchLimit.Kind;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class Bots {
    enum Use {
        ALL, PLAYER, RANDOM, EVALUATION, OPPONENT, ANALYST, RECALL;

        static void checkRoles(Bot b, Args refs) {
            for (Use role : List.of(Use.EVALUATION, Use.RECALL))
                if (b.id().equals(refs.text(role)) && !role.accepts(b))
                    throw new IllegalArgumentException("Select another " + Args.lower(role) + " engine first.");
        }

        boolean accepts(Bot bot) {
            return switch (this) {
                case RANDOM -> !bot.maia();
                case EVALUATION -> bot.evaluator();
                case RECALL -> !bot.maia();
                default -> true;
            };
        }
    }

    private final Platform context;
    private final Preferences roles;
    private final Map<Use,Bot> defaults = new java.util.concurrent.ConcurrentHashMap<>();
    private final Profiles savedProfiles;
    final Presets presets = new Presets();

    Bots(Platform context) {
        this.context = context;
        savedProfiles = new Profiles();
        roles = context.preferences("bot_games");
        var limit = new GameSettings(context).getSurvivalLimit();
        defaults.put(Use.EVALUATION, Bot.configured("starter-survival", "Stockfish - Survival",
                Engine.STOCKFISH, 20, limit.kind(), limit.value(), 1, 16));
        defaults.put(Use.ANALYST, Bot.configured("starter-analysis", "Stockfish - Analysis",
                Engine.STOCKFISH, 20, Kind.DEPTH, Kind.DEPTH.initial, 1, 16));
        defaults.put(Use.OPPONENT, Bot.configured("starter-maia", "Maia 3 - 2000",
                Engine.MAIA, 2000, Kind.NODES, 1, 1, 0));
        defaults.put(Use.RECALL, Bot.configured("starter-recall", "Stockfish - Recall",
                Engine.STOCKFISH, 20, Kind.DEPTH, 16, 1, 16));
    }

    List<Bot> choices(Use use, boolean calibrated) {
        List<Bot> result = new ArrayList<>(savedProfiles.read().values());
        result.sort(Comparator.comparing(Bot::name, String.CASE_INSENSITIVE_ORDER));
        if (calibrated) {
            presets.ensureLoaded();
            result.addAll(presets.registry.values());
        }
        result.removeIf(bot -> !use.accepts(bot));
        return result;
    }

    Bot find(String id) {
        Bot saved = savedProfiles.read().get(id);
        if (saved != null) return saved;
        if (id.startsWith("maia3-") || id.startsWith("sf19-")) presets.ensureLoaded();
        return presets.registry.get(id);
    }

    Bot require(String id, Use use) {
        Bot bot = find(id);
        if (bot == null || !use.accepts(bot)) throw new IllegalArgumentException("Select a compatible configuration.");
        return bot;
    }

    Bot opponent(boolean random) {
        Bot selected = selected(Use.OPPONENT);
        return random && selected.maia() ? selected(Use.EVALUATION) : selected;
    }

    Bot selected(Use use) {
        Bot fallback = defaults.get(use);
        Bot saved = find(roles.getString(use.name(), fallback.id()));
        return saved != null && use.accepts(saved) ? saved : fallback;
    }

    void select(Use use, String id) {
        roles.edit().putString(use.name(), require(id, use).id()).apply();
    }

    String conflict(String id, Bot replacement) {
        for (Use use : defaults.keySet()) {
            if (selected(use).id().equals(id) && (replacement == null || !use.accepts(replacement)))
                return "Choose another configuration for " + Args.lower(use) + " first.";
        }
        return null;
    }

    void validate(Bot bot) {
        if (bot.estimate() != null || presets.registry.containsKey(bot.id()))
            throw new IllegalArgumentException("Duplicate a calibrated preset to edit it.");
        savedProfiles.checkName(bot);
        String conflict = conflict(bot.id(), bot);
        if (conflict != null) throw new IllegalArgumentException(conflict);
    }

    public void save(Bot bot) {
        validate(bot);
        savedProfiles.write(bot.id(), bot.encode());
    }

    void delete(String id) {
        if (!savedProfiles.read().containsKey(id)) throw new IllegalArgumentException("Unknown configuration");
        String conflict = conflict(id, null);
        if (conflict != null) throw new IllegalArgumentException(conflict);
        savedProfiles.write(id, "");
    }

    final class Presets {
        private final java.util.concurrent.locks.ReentrantLock lock = new java.util.concurrent.locks.ReentrantLock();
        private final Map<String,Bot> registry = new java.util.concurrent.ConcurrentSkipListMap<>();

        void load() throws IOException {
            lock.lock();
            try {
                if (!registry.isEmpty()) return;
                try (BufferedReader rows = new BufferedReader(new InputStreamReader(
                        context.asset("calibration.txt"), StandardCharsets.UTF_8))) {
                    for (String line = rows.readLine(); line != null; line = rows.readLine()) {
                        Bot bot = Bot.parse(line);
                        registry.put(bot.id(), bot);
                    }
                } catch (IOException failure) {
                    registry.clear();
                    throw failure;
                }
            } finally {
                lock.unlock();
            }
        }

        Bot nearest(Rating rating, boolean random) {
            Map<String,Double> estimates = new java.util.concurrent.ConcurrentSkipListMap<>();
            for (Bot bot : registry.values())
                if (!random || !bot.maia()) estimates.put(bot.id(), bot.estimate());
            return registry.get(rating.nearest(estimates).orElseThrow(IllegalStateException::new));
        }

        private void ensureLoaded() {
            try {
                load();
            } catch (IOException problem) {
                throw new UncheckedIOException(problem);
            }
        }
    }

    private final class Profiles {
        private final Preferences rows = context.preferences("bots");

        void checkName(Bot bot) {
            for (Bot other : read().values())
                if (!other.id().equals(bot.id()) && other.name().equalsIgnoreCase(bot.name()))
                    throw new IllegalArgumentException("That name is already in use.");
        }

        // Legacy rows use the original name as preference key. Keep that key on rename
        // so sync updates one record. An empty value propagates a deletion.
        private Map<String,Bot> read() {
            Map<String,Bot> result = new java.util.concurrent.ConcurrentSkipListMap<>();
            result.put("starter-generation", Bot.configured("starter-generation", "Maia 3 - 1800",
                    Engine.MAIA, 1800, Kind.NODES, 1, 1, 0));
            result.put("starter-patricia", Bot.configured("starter-patricia", "Patricia - Recall",
                    Engine.PATRICIA, 21, Kind.DEPTH, 6, 1, 32));
            for (Bot bot : defaults.values()) result.put(bot.id(), bot);
            for (var entry : rows.getAll().entrySet()) {
                String row = entry.getValue().toString();
                if (row.isEmpty()) result.remove(entry.getKey());
                else {
                    Bot bot = Bot.parse(row);
                    result.put(bot.id(), bot);
                }
            }
            return result;
        }

        private String key(String id) {
            for (var entry : rows.getAll().entrySet())
                if (entry.getValue().toString().startsWith(id + "|")) return entry.getKey();
            return id;
        }

        private void write(String id, String row) {
            String field = key(id);
            rows.edit().putString(field, row).apply();
            context.preferences("bot_dates").edit().putString(field, Long.toString(System.currentTimeMillis())).apply();
        }
    }
}
