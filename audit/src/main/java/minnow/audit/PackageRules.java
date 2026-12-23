package minnow.audit;

import com.android.tools.lint.detector.api.Issue;
import java.util.Comparator;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

import static minnow.audit.LanguageDetector.rule;

final class PackageRules {
    static final Issue ANDROID = rule("PortableForbidsAndroid",
            "Keep Android APIs and resources in the Android layer.");
    static final Issue PLATFORM = rule("PortableForbidsPlatform",
            "Portable code cannot depend on Minnow's platform services or UI.");
    static final Issue CHESS = rule("ChessForbidsEngine",
            "Keep chess rules and parsing independent of engines and training.");
    static final Issue ENGINE = rule("EngineForbidsTraining",
            "Engine code cannot depend on training modes.");

    private static final String ROOT = "io.github.raiven4ever.minnow.";
    private static final Set<String> PORTABLE = Set.of("chess", "engine", "training");
    private static final Set<String> PLATFORM_TYPES = Set.of("android", "ui", "MainActivity");
    private final String layer;
    final SortedMap<Issue, String> violations = new TreeMap<>(Comparator.comparing(Issue::getId));

    PackageRules(String packageName) {
        layer = layerOf(packageName);
    }

    private static String layerOf(String name) {
        if (!name.startsWith(ROOT)) return "";
        int end = name.indexOf('.', ROOT.length());
        return name.substring(ROOT.length(), end < 0 ? name.length() : end);
    }

    void check(String name) {
        if (name == null || !PORTABLE.contains(layer)) return;
        Issue issue = forbiddenDependency(name, layerOf(name));
        if (issue != null) violations.putIfAbsent(issue, name);
    }

    private static boolean isAndroid(String name, String target) {
        return name.startsWith("android.") || name.startsWith("androidx.")
                || name.startsWith("dalvik.") || target.equals("R") || target.equals("BuildConfig");
    }

    private Issue forbiddenDependency(String name, String target) {
        if (isAndroid(name, target)) return ANDROID;
        if (PLATFORM_TYPES.contains(target)) return PLATFORM;
        if (layer.equals("chess") && (target.equals("engine") || target.equals("training"))) return CHESS;
        if (layer.equals("engine") && target.equals("training")) return ENGINE;
        return null;
    }
}
