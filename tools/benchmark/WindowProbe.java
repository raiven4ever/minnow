import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.concurrent.*;
import javax.accessibility.*;

/** In-process driver. Dispatch only through this JVM's Compose accessibility tree. */
public final class WindowProbe {
    private static Frame window;
    private static Robot robot;

    private static <T> T edt(Callable<T> block) throws Exception {
        FutureTask<T> task = new FutureTask<>(block);
        EventQueue.invokeAndWait(task);
        return task.get();
    }

    private static AccessibleContext find(Accessible node, String label, boolean actionable) {
        if (node == null) return null;
        AccessibleContext context = node.getAccessibleContext();
        if (context == null) return null;
        String title = context.getAccessibleName();
        String desc = context.getAccessibleDescription();
        if ((label.equals(title) || label.equals(desc) || (desc != null && desc.startsWith(label + " "))
                || (title != null && title.startsWith(label + ",")))
                && context.getAccessibleStateSet().contains(AccessibleState.ENABLED)
                && context.getAccessibleStateSet().contains(AccessibleState.SHOWING)) {
            if (!actionable) return context;
            // Compose can expose the text and its button as separate accessibility nodes.
            var owner = context;
            for (int depth = 0; owner != null && depth < 4; depth++) {
                var action = owner.getAccessibleAction();
                if (action != null && action.getAccessibleActionCount() > 0
                        && owner.getAccessibleStateSet().contains(AccessibleState.ENABLED)) return owner;
                var parent = owner.getAccessibleParent();
                owner = parent == null ? null : parent.getAccessibleContext();
            }
        }
        for (int i = 0; i < context.getAccessibleChildrenCount(); ++i) {
            var result = find(context.getAccessibleChild(i), label, actionable);
            if (result != null) return result;
        }
        return null;
    }

    private static AccessibleContext waitFor(String label, boolean actionable) throws Exception {
        long deadline = System.nanoTime() + 30_000_000_000L;
        do {
            var found = edt(() -> {
                if (window == null) for (Frame f : Frame.getFrames())
                    if ("Minnow".equals(f.getTitle()) && f.isShowing()) {
                        window = f;
                        // Robot reads desktop pixels. Keep this disposable probe visible on both builds.
                        window.setAlwaysOnTop(true);
                        window.toFront();
                        window.requestFocus();
                    }
                return window == null ? null : find(window, label, actionable);
            });
            if (found != null) return found;
            Thread.sleep(5);
        } while (System.nanoTime() < deadline);
        throw new IOException("Timeout looking for " + label);
    }

    private static Rectangle bounds(AccessibleContext node) throws Exception {
        return edt(() -> {
            var c = node.getAccessibleComponent();
            return new Rectangle(c.getLocationOnScreen(), c.getSize());
        });
    }

    private static BufferedImage capture(Rectangle box) throws IOException {
        if (!window.isActive() || !window.getBounds().contains(box))
            throw new IOException("Benchmark window obscured, inactive or clipped: " + box);
        return robot.createScreenCapture(box);
    }

    private static boolean changed(BufferedImage before, BufferedImage after) {
        int count = 0;
        for (int y = 0; y < before.getHeight(); y += 2)
            for (int x = 0; x < before.getWidth(); x += 2)
                if (before.getRGB(x,y) != after.getRGB(x,y) && ++count >= 18) return true;
        return false;
    }

    private static boolean painted(BufferedImage image) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y += 2)
            for (int x = 0; x < image.getWidth(); x += 2)
                if (((image.getRGB(x,y) >> 8) & 255) < 125 && ++count > 12) return true;
        return false;
    }

    private static void action(String from, String to, String metric) throws Exception {
        Thread.sleep(250);
        var control = waitFor(from, true);
        if (!window.isActive()) {
            edt(() -> { window.toFront(); window.requestFocus(); return null; });
            Thread.sleep(200);
        }
        Rectangle box = bounds(control);
        BufferedImage prior = capture(box);
        var action = edt(control::getAccessibleAction);
        if (action == null) throw new IOException("No action on " + from);
        long start = System.nanoTime();
        if (!edt(() -> action.doAccessibleAction(0))) throw new IOException("Rejected " + from);
        var target = waitFor(to, false);
        long refresh = System.nanoTime() + 250_000_000L;
        while (!changed(prior, capture(box)) || (!metric.isEmpty() && !metric.equals("board_ms") && !painted(capture(bounds(target))))) {
            if (System.nanoTime() - start > 15_000_000_000L) throw new IOException("No visible change at " + from);
            // An asynchronous load can replace an accessibility node before its first paint.
            if (System.nanoTime() >= refresh) {
                target = waitFor(to, false);
                refresh = System.nanoTime() + 250_000_000L;
            }
            Thread.sleep(4);
        }
        double ms = (System.nanoTime() - start) / 1e6;
        var ready = target;
        if (metric.equals("board_ms") && !edt(() -> ready.getAccessibleStateSet().contains(AccessibleState.SELECTED)))
            throw new IOException("Square did not become selected " + to);
        if (!metric.isEmpty()) System.out.println("OBS " + metric + " " + ms);
    }

    private static void measure(int count) throws Exception {
        var play = waitFor("Play Standard", true);
        robot = new Robot();
        Rectangle button = bounds(play);
        long deadline = System.nanoTime() + 10_000_000_000L;
        for (;;) {
            var image = capture(button);
            if ((image.getRGB(14, image.getHeight()/2) & 0xffffff) == 0x395f3b) break;
            if (System.nanoTime() > deadline) throw new IOException("Home did not paint " + button
                    + " observed RGB " + Integer.toHexString(image.getRGB(14, image.getHeight()/2) & 0xffffff));
            Thread.sleep(5);
        }
        System.out.println("OBS ready_epoch_ms " + System.currentTimeMillis());
        Thread.sleep(1500);
        System.out.println("IDLE");
        if (System.in.read() < 0) throw new IOException("Missing driver");
        for (int i = 0; i < count / 2; i++) {
            action("Play modes", "Fischer Random", "navigation_ms");
            action("Back", "Play Standard", "navigation_ms");
        }
        action("Analysis", "e2", "");
        Thread.sleep(900);
        for (int i = 0; i < count; i++) {
            String square = (i % 2 == 0) ? "e2" : "d2";
            action(square, square, "board_ms");
        }
        action("Back", "Play Standard", "");
        action("Library", "Fixture 1000", "library_ms");
        System.out.println("DONE");
    }

    public static void main(String[] args) throws Exception {
        new Thread(() -> {
            try {
                measure(Integer.parseInt(args[0]));
                System.exit(0);
            } catch (Throwable error) {
                error.printStackTrace();
                System.exit(2);
            }
        }, "benchmark").start();
        Class.forName("io.github.raiven4ever.minnow.desktop.WindowKt").getMethod("main").invoke(null);
    }
}
