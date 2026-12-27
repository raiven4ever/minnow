package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.desktop.Lute;
import io.github.raiven4ever.minnow.desktop.Windows;
import io.github.raiven4ever.minnow.sdk.*;
import java.nio.file.Path;
import java.util.*;

/** Untimed observation of the unmodified rewrite JAR, not part of the latency sample. */
public class RoundTrips {
    public static void main(String[] args) throws Exception {
        var folder = Path.of(args[0]);
        var platform = new Windows(folder, folder);
        var controller = new TrainingController(platform, state -> {});
        var sdk = new Bindings(controller, true);
        try (var stream = RoundTrips.class.getResourceAsStream("/features.zip");
             var vm = new Lute(FeatureBundle.load(stream))) {
            var data = controller.practice.library.load();
            sdk.state = new TrainingController.Home("", 0, controller.practice.recall.getDeck(), null, null);
            vm.step(sdk, 0, Wire.encode(null));
            for (int count : new int[]{0, 1, 10, 100, 500, 1000}) {
                var rows = new Library.Data(data.items().subList(0, count), data.collections());
                sdk.state = new LibraryController.Screen(rows, "", "", 0, 0, false);
                Map<String,Integer> calls = new TreeMap<>();
                byte[] frame = vm.step((name, input) -> {
                    calls.merge(name, 1, Integer::sum);
                    return sdk.invoke(name, input);
                }, 0, Wire.encode(null));
                int total = calls.values().stream().mapToInt(Integer::intValue).sum();
                System.out.println(count + "," + total + "," + calls.getOrDefault("library.description", 0)
                        + "," + frame.length);
            }
        } finally {
            controller.close();
            platform.shutdown();
        }
        System.exit(0);
    }
}
