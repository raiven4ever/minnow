package dev.minnow.benchmark;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.*;
import java.util.*;

/** Runs in a separate process so the app can actually be started cold. */
public final class Probe extends Instrumentation {
    private static final String PKG = "io.github.raiven4ever.minnow";
    private UiAutomation ui;
    private Bundle args;

    @Override public void onCreate(Bundle input) {
        args = input;
        start();
    }

    private void emit(String key, Object value) {
        Bundle result = new Bundle();
        result.putString("obs", key + " " + value);
        sendStatus(1, result);
    }

    private String shell(String command) throws IOException {
        try (var input = new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command))) {
            return new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private AccessibilityNodeInfo find(AccessibilityNodeInfo n, String label) {
        if (n == null) return null;
        String desc = String.valueOf(n.getContentDescription());
        if (n.isEnabled() && n.isVisibleToUser() && (label.equals(String.valueOf(n.getText()))
                || desc.equals(label) || desc.startsWith(label + " "))) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            var child = find(n.getChild(i), label);
            if (child != null) return child;
        }
        return null;
    }

    private AccessibilityNodeInfo await(String label) throws IOException {
        long deadline = SystemClock.uptimeMillis() + 40000;
        do {
            ui.clearCache();
            var root = ui.getRootInActiveWindow();
            if (root != null && PKG.contentEquals(String.valueOf(root.getPackageName()))) {
                var n = find(root, label);
                if (n != null) return n;
            }
            SystemClock.sleep(8);
        } while (SystemClock.uptimeMillis() < deadline);
        var root = ui.getRootInActiveWindow();
        if (root != null && PKG.contentEquals(String.valueOf(root.getPackageName()))) labels(root);
        throw new IOException("No visible " + label);
    }

    private void labels(AccessibilityNodeInfo n) {
        if (n == null) return;
        if (n.getText() != null) emit("text", n.getText());
        if (n.getContentDescription() != null) emit("description", n.getContentDescription());
        for (int i = 0; i < n.getChildCount(); i++) labels(n.getChild(i));
    }

    private static Rect bounds(AccessibilityNodeInfo node) {
        var box = new Rect();
        node.getBoundsInScreen(box);
        return box;
    }

    private static AccessibilityNodeInfo button(AccessibilityNodeInfo n) throws IOException {
        while (n != null && !n.isClickable()) n = n.getParent();
        if (n == null || !n.isEnabled()) throw new IOException("Missing enabled action");
        return n;
    }

    private static double elapsed(long start) {
        return (SystemClock.elapsedRealtimeNanos() - start) / 1e6;
    }

    private void paint(Rect box, int color) throws IOException {
        long deadline = SystemClock.uptimeMillis() + 12000;
        do {
            Bitmap bitmap = ui.takeScreenshot();
            if (bitmap == null) throw new IOException("No display capture");
            int count = 0;
            try {
                if (!box.intersect(0, 0, bitmap.getWidth(), bitmap.getHeight())) throw new IOException("Offscreen");
                for (int y = box.top; y < box.bottom; y += 3) {
                    for (int x = box.left; x < box.right; x += 3) {
                        int px = bitmap.getPixel(x,y);
                        boolean ink = ((px >> 8) & 255) < 125;
                        if ((color == 0 ? ink : (px & 0xffffff) == color) && ++count > 12) return;
                    }
                }
            } finally {
                bitmap.recycle();
            }
        } while (SystemClock.uptimeMillis() < deadline);
        throw new IOException("No paint at " + box);
    }

    private void tap(String from, String to, String metric) throws IOException {
        SystemClock.sleep(250);
        var source = button(await(from));
        long start = SystemClock.elapsedRealtimeNanos();
        if (!source.performAction(AccessibilityNodeInfo.ACTION_CLICK)) throw new IOException("Click failed " + from);
        var target = await(to);
        if ("board_ms".equals(metric)) {
            Rect r = bounds(target);
            r.bottom = r.top + r.height() / 10;
            paint(r, 0x142827);
        } else if (to.equals("Play Standard")) {
            paint(bounds(button(target)), 0x395f3b);
        } else {
            paint(bounds(target), 0);
        }
        if (!metric.isEmpty()) emit(metric, elapsed(start));
    }

    private void processes(String key) throws IOException {
        String list = shell("ps -A -o PID,PPID,RSS,TIME+,NAME");
        String root = shell("pidof " + PKG).trim();
        Set<String> tree = new HashSet<>();
        tree.add(root);
        String[] lines = list.trim().split("\n");
        int count;
        do {
            count = tree.size();
            for (String line : lines) {
                String[] fields = line.trim().split("\\s+", 5);
                if (fields.length == 5 && tree.contains(fields[1])) tree.add(fields[0]);
            }
        } while (count < tree.size());
        emit(key + "_time", SystemClock.elapsedRealtimeNanos());
        emit(key + "_root", root);
        for (String line : lines)
            if (tree.contains(line.trim().split("\\s+")[0])) emit(key, line.trim());
    }

    @Override public void onStart() {
        try {
            ui = getUiAutomation();
            int events = Integer.parseInt(args.getString("events"));
            long start = SystemClock.elapsedRealtimeNanos();
            shell("am start -n " + PKG + "/.MainActivity");
            paint(bounds(button(await("Play Standard"))), 0x395f3b);
            emit("startup_ms", elapsed(start));
            SystemClock.sleep(1500);
            processes("before");
            SystemClock.sleep(Long.parseLong(args.getString("idle")));
            processes("after");
            for (int i = 0; i < events / 2; i++) {
                tap("Play modes", "Fischer Random", "navigation_ms");
                tap("Back", "Play Standard", "navigation_ms");
            }
            tap("Analysis", "e2", "");
            SystemClock.sleep(900);
            for (int i = 0; i < events; i++) {
                String square = i % 2 == 0 ? "e2" : "d2";
                tap(square, square, "board_ms");
            }
            tap("Back", "Play Standard", "");
            tap("Library", "Fixture 1000", "library_ms");
            emit("done", 1);
        } catch (Exception failure) {
            emit("failure", failure.toString());
        }
        finish(0, new Bundle());
    }
}
