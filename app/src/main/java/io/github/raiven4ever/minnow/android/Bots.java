package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.content.SharedPreferences;
import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.training.Rating;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class Bots {
    private final Context context;
    private final SharedPreferences profiles;
    private final Map<String,Bot> registry = new java.util.concurrent.ConcurrentSkipListMap<>();

    Bots(Context context) {
        this.context = context;
        profiles = context.getSharedPreferences("bots", Context.MODE_PRIVATE);
    }

    void load() throws IOException {
        if (!registry.isEmpty()) return;
        try (BufferedReader rows = new BufferedReader(new InputStreamReader(
                context.getAssets().open("calibration.txt"), StandardCharsets.UTF_8))) {
            for (String line = rows.readLine(); line != null; line = rows.readLine()) {
                Bot bot = Bot.parse(line);
                registry.put(bot.id(), bot);
            }
        } catch (IOException failure) {
            registry.clear();
            throw failure;
        }
    }

    Bot nearest(Rating rating, boolean random) {
        Map<String,Double> estimates = new java.util.concurrent.ConcurrentSkipListMap<>();
        for (Bot bot : registry.values())
            if (!random || !bot.maia()) estimates.put(bot.id(), bot.estimate());
        return registry.get(rating.nearest(estimates).orElseThrow(IllegalStateException::new));
    }

    public List<Bot> saved() {
        List<Bot> result = new ArrayList<>();
        for (Object value : profiles.getAll().values()) result.add(Bot.parse(value.toString()));
        return result;
    }

    public List<Bot> choices(boolean random) {
        List<Bot> result = saved();
        result.addAll(registry.values());
        if (random) result.removeIf(Bot::maia);
        return result;
    }

    public void save(Bot bot) {
        profiles.edit().putString(bot.name(), bot.encode()).apply();
    }
}
