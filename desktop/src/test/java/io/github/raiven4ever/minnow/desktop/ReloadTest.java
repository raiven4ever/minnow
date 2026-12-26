package io.github.raiven4ever.minnow.desktop;

import static org.junit.Assert.*;
import io.github.raiven4ever.minnow.session.*;
import java.awt.EventQueue;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.ZipInputStream;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

/** Real Windows process, file observer and controller, isolated from the installed app and working tree. */
public class ReloadTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final BlockingQueue<Workspace.Frame> frames = new LinkedBlockingQueue<>();
    private final BlockingQueue<String> errors = new LinkedBlockingQueue<>();

    @Test public void editsKeepDraftAndBadLoadKeepsPreviousMachine() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        Path root = temp.newFolder("luau").toPath();
        try (var zip = new ZipInputStream(DesktopFeatures.packaged())) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                Path file = root.resolve(entry.getName()).normalize();
                assertTrue(file.startsWith(root));
                Files.createDirectories(file.getParent());
                Files.copy(zip, file);
            }
        }
        var platform = new Windows(temp.newFolder("store").toPath(), Path.of("."));
        var controller = new TrainingController(platform, state -> {});
        var sdk = new Bindings(controller, true);
        String old = System.setProperty("minnow.workspace", root.toString());
        try (var runtime = new Workspace(sdk, Lute::new, frames::add, errors::add)) {
            runtime.update(new TrainingController.Home("", 3, controller.practice.recall.getDeck(), null, null));
            try (var observer = new DesktopFeatures(runtime::load, errors::add)) {
                var home = await("Play Standard");
                int settings = event(home.data(), "Settings");
                EventQueue.invokeAndWait(() -> runtime.send(settings, null));
                await("Game settings");
                Path view = root.resolve("features/home/view.luau");
                String source = Files.readString(view);
                Files.writeString(view, source.replace("Play Standard", "Start standard chess"));
                var updated = await("Start standard chess");
                assertTrue(updated.data().toString().contains("Game settings"));
                Files.writeString(view, source.substring(0, source.lastIndexOf("end")));
                assertNotNull("invalid edit was not rejected", errors.poll(15, TimeUnit.SECONDS));
                EventQueue.invokeAndWait(() -> runtime.send(0, null));
                await("Start standard chess");
                Files.writeString(view, source);
                await("Play Standard");
            }
        } finally {
            if (old == null) System.clearProperty("minnow.workspace");
            else System.setProperty("minnow.workspace", old);
            controller.close();
            platform.shutdown();
        }
    }

    private Workspace.Frame await(String text) throws InterruptedException {
        Workspace.Frame frame;
        do {
            frame = frames.poll(15, TimeUnit.SECONDS);
            assertNotNull("No frame for " + text + " " + errors, frame);
        } while (!frame.data().toString().contains(text));
        return frame;
    }

    private static int event(Map<?,?> node, String label) {
        if (label.equals(node.get("text"))) return ((Number) node.get("event")).intValue();
        if (node.get("children") instanceof List<?> children) for (Object child : children) {
            int event = event((Map<?,?>) child, label);
            if (event != 0) return event;
        }
        return 0;
    }
}
