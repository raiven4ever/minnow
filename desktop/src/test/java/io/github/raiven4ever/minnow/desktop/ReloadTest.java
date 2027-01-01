package io.github.raiven4ever.minnow.desktop;

import static org.junit.Assert.*;
import io.github.raiven4ever.minnow.session.*;
import io.github.raiven4ever.minnow.sdk.FeatureBundle;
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

    @Test public void profileSurvivesInstallerChange() throws Exception {
        var root = temp.newFolder("profile").toPath();
        var data = root.resolve("MinnowData");
        assertEquals(data, Windows.profile(root));
        var legacy = Files.createDirectory(root.resolve("Minnow"));
        Files.createFile(legacy.resolve("minnow.db"));
        assertEquals(legacy, Windows.profile(root));
        Files.createDirectories(data);
        Files.move(legacy.resolve("minnow.db"), data.resolve("minnow.db"));
        assertEquals(data, Windows.profile(root));
    }

    @Test public void settingsSurviveReopen() throws Exception {
        var host = new Windows(temp.newFolder("settings").toPath(), Path.of("."));
        try {
            SettingsCheck.run(host);
        } finally {
            host.shutdown();
        }
    }

    @Test public void editsKeepDraftAndBadLoadKeepsPreviousMachine() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        checkReload(unpack());
    }

    private Path unpack() throws Exception {
        Path root = temp.newFolder("luau").toPath();
        try (var zip = new ZipInputStream(DesktopFeatures.packaged())) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                Path file = root.resolve(entry.getName()).normalize();
                assertTrue(file.startsWith(root));
                Files.createDirectories(file.getParent());
                Files.copy(zip, file);
            }
        }
        return root;
    }

    private void checkReload(Path root) throws Exception {
        var platform = new Windows(temp.newFolder("store").toPath(), Path.of("."));
        var active = new java.util.concurrent.atomic.AtomicReference<Workspace>();
        var controller = new TrainingController(platform, state -> active.get().update(state));
        var sdk = new Bindings(controller, true);
        String old = System.setProperty("minnow.workspace", root.toString());
        try (var launcher = new Lute.Launcher();
             var runtime = new Workspace(sdk, launcher, frames::add, errors::add)) {
            active.set(runtime);
            runtime.update(new TrainingController.Home("", 3, controller.practice.recall.getDeck(), null, null));
            try (var observer = new DesktopFeatures(runtime::load, errors::add)) {
                var home = await("Play Standard");
                int settings = event(home.data(), "Settings");
                EventQueue.invokeAndWait(() -> runtime.send(settings, null));
                var page = await("Training window");
                assertTrue(page.data().toString().contains("Version " + platform.version()));
                int frozen = event(page.data(), "Frozen");
                EventQueue.invokeAndWait(() -> runtime.send(frozen, 2));
                var frozenPage = await("Streak target");
                assertTrue(frozenPage.data().toString().contains("value=7"));
                int target = event(frozenPage.data(), "Streak target");
                EventQueue.invokeAndWait(() -> runtime.send(target, "5"));
                await("value=5");
                Path view = root.resolve("features/settings/view.luau");
                String source = Files.readString(view);
                Files.writeString(view, source.replace("Training window", "Updated window"));
                var updated = await("Updated window");
                assertTrue(updated.data().toString().contains("Streak target"));
                Files.writeString(view, source.substring(0, source.lastIndexOf("end")));
                assertNotNull("invalid edit was not rejected", errors.poll(15, TimeUnit.SECONDS));
                click(runtime, updated, "Evaluation engine");
                var choices = await("Edit Stockfish - Survival");
                assertFalse(choices.data().toString().contains("Maia 3"));
                click(runtime, choices, "Edit Stockfish - Survival");
                click(runtime, await("Edit configuration"), "Duplicate configuration");
                var copy = await("New configuration");
                int name = event(copy.data(), "Name");
                EventQueue.invokeAndWait(() -> runtime.send(name, "Quick"));
                click(runtime, await("value=Quick"), "Save configuration");
                click(runtime, await("Quick /"), "Save");
                var returned = await("Play Standard");
                assertTrue(controller.practice.settings.window().frozen());
                assertEquals(5, controller.practice.settings.window().frozenTarget());
                click(runtime, returned, "Analysis");
                click(runtime, await("Starting position"), "Settings");
                click(runtime, await("Analysis settings"), "Engine");
                click(runtime, await("Edit Quick"), "Edit Quick");
                int depth = event(await("Edit configuration").data(), "Depth");
                EventQueue.invokeAndWait(() -> runtime.send(depth, "12"));
                click(runtime, await("value=12"), "Save configuration");
                click(runtime, await("depth 12"), "Done");
                assertTrue(await("Starting position").data().toString().contains("Quick"));
                Files.writeString(view, source);
            }
        } finally {
            if (old == null) System.clearProperty("minnow.workspace");
            else System.setProperty("minnow.workspace", old);
            controller.close();
            platform.shutdown();
        }
    }

    @Test public void deckHierarchyAndCardMoves() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        var platform = new Windows(temp.newFolder("decks").toPath(), Path.of("."));
        SettingsCheck.seedCards(platform);
        var active = new java.util.concurrent.atomic.AtomicReference<Workspace>();
        var controller = new TrainingController(platform, state -> active.get().update(state));
        try (var launcher = new Lute.Launcher();
             var runtime = new Workspace(new Bindings(controller, true), launcher, frames::add, errors::add)) {
            active.set(runtime);
            var bundle = FeatureBundle.load(DesktopFeatures.packaged());
            EventQueue.invokeAndWait(() -> {
                runtime.update(new TrainingController.Home("", 0, controller.practice.recall.getDeck(), null, null));
                runtime.load(bundle);
            });
            click(runtime, await("Play Standard"), "Recall");
            var decks = await("Create deck");
            for (var name : List.of("Opening", "Middlegame", "Endgame", "Games", "Review all"))
                assertTrue(name, event(decks.data(), name) > 0);
            var before = controller.practice.recall.getDeck();
            click(runtime, decks, "Opening");
            click(runtime, await("Create subdeck"), "Create subdeck");
            var editor = await("Save deck");
            EventQueue.invokeAndWait(() -> runtime.send(event(editor.data(), "Deck name"), "Sicilian"));
            click(runtime, await("Sicilian"), "Save deck");
            var tree = await("Collapse Opening");
            assertTrue(tree.data().toString().contains("Sicilian"));
            click(runtime, tree, "Opening");
            click(runtime, await("Move deck"), "Move deck");
            var picker = await("Top level");
            assertFalse(picker.data().toString().contains("Sicilian"));
            EventQueue.invokeAndWait(() -> runtime.send(((Number) picker.data().get("back")).intValue(), null));
            click(runtime, await("Browse cards"), "Browse cards");
            click(runtime, await("Move selected cards"), "Puzzle 1");
            click(runtime, await("Selected"), "Move selected cards");
            click(runtime, await("Choose deck"), "    Sicilian");
            click(runtime, await("Collapse Opening"), "Opening");
            assertTrue(event(await("Review with subdecks").data(), "Review with subdecks") > 0);
            assertEquals(before.cards(), controller.practice.recall.getDeck().cards());
            assertEquals(before.events(), controller.practice.recall.getDeck().events());
            assertTrue(errors.toString(), errors.isEmpty());
        } finally {
            controller.close();
            platform.shutdown();
        }
    }

    @Test public void linkedAndLocalGamesUseTheSameCards() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        var platform = new Windows(temp.newFolder("config").toPath(), Path.of("."));
        VisualSeed.populate(platform);
        var active = new java.util.concurrent.atomic.AtomicReference<Workspace>();
        var controller = new TrainingController(platform, state -> active.get().update(state));
        try (var launcher = new Lute.Launcher();
             var runtime = new Workspace(new Bindings(controller, true), launcher, frames::add, errors::add)) {
            active.set(runtime);
            var bundle = FeatureBundle.load(DesktopFeatures.packaged());
            EventQueue.invokeAndWait(() -> {
                runtime.update(new TrainingController.Home("", 0, controller.practice.recall.getDeck(), null, null));
                runtime.load(bundle);
            });
            click(runtime, await("Play Standard"), "Library");
            var local = await("Alex Chen vs Sam Roy");
            assertTrue(local.data().toString().contains("kind=card"));
            assertTrue(local.data().toString().contains("replay="));
            EventQueue.invokeAndWait(() -> runtime.send(event(local.data(), "Collections"), 3));
            click(runtime, await("Club archives"), "Club archives");
            var linked = await("Latest games");
            if (!linked.data().toString().contains("kind=card")) linked = await("kind=card");
            assertTrue(linked.data().toString().contains("replay="));
            assertTrue(event(linked.data(), "Sort & view") > 0);
            assertTrue(event(linked.data(), "Manage") > 0);
            assertFalse(linked.data().toString().contains("Unlink"));
            click(runtime, linked, "Alex Chen vs Sam Roy");
            var item = await("Hide game");
            assertTrue(event(item.data(), "Copy to Library") > 0);
            assertEquals(0, event(item.data(), "Edit"));
            click(runtime, item, "Hide game");
            click(runtime, await("Latest games"), "Hidden");
            var hidden = await("Hidden games");
            if (!hidden.data().toString().contains("kind=card")) hidden = await("kind=card");
            click(runtime, hidden, "Alex Chen vs Sam Roy");
            click(runtime, await("Restore game"), "Restore game");
            await("No hidden games");
            assertTrue(errors.toString(), errors.isEmpty());
        } finally {
            controller.close();
            platform.shutdown();
        }
    }

    @Test public void practiceSourceAndUnavailableGames() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        var platform = new Windows(temp.newFolder("config").toPath(), Path.of("."));
        var active = new java.util.concurrent.atomic.AtomicReference<Workspace>();
        var controller = new TrainingController(platform, state -> active.get().update(state));
        try (var launcher = new Lute.Launcher();
             var runtime = new Workspace(new Bindings(controller, true), launcher, frames::add, errors::add)) {
            active.set(runtime);
            var bundle = FeatureBundle.load(DesktopFeatures.packaged());
            EventQueue.invokeAndWait(() -> {
                runtime.update(new TrainingController.Home("", 0, controller.practice.recall.getDeck(), null, null));
                runtime.load(bundle);
            });
            click(runtime, await("Play Standard"), "Survive");
            click(runtime, await("Phase practice"), "Middlegame");
            var config = await("White engine");
            assertTrue(event(config.data(), "Black engine") > 0);
            int source = event(config.data(), "From games");
            EventQueue.invokeAndWait(() -> runtime.send(source, 2));
            var from = await("Exclude recent games");
            assertTrue(from.data().toString().contains("Original"));
            click(runtime, from, "Start practice");
            click(runtime, await("No playable game matches"), "Change practice configuration");
            assertTrue(await("Exclude recent games").data().toString().contains("Phase transition"));
            assertTrue(errors.toString(), errors.isEmpty());
        } finally {
            controller.close();
            platform.shutdown();
        }
    }

    @Test public void pinnedOpeningSurvivesProcessRestart() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        var path = temp.newFolder("pins").toPath();
        pin(path, false);
        frames.clear();
        pin(path, true);
    }

    private void pin(Path path, boolean saved) throws Exception {
        var platform = new Windows(path, Path.of("."));
        var active = new java.util.concurrent.atomic.AtomicReference<Workspace>();
        var controller = new TrainingController(platform, state -> active.get().update(state));
        try (var launcher = new Lute.Launcher();
             var runtime = new Workspace(new Bindings(controller, true), launcher, frames::add, errors::add)) {
            active.set(runtime);
            var bundle = FeatureBundle.load(DesktopFeatures.packaged());
            EventQueue.invokeAndWait(() -> {
                runtime.update(new TrainingController.Home("", 0, controller.practice.recall.getDeck(), null, null));
                runtime.load(bundle);
            });
            click(runtime, await("Play Standard"), "Survive");
            click(runtime, await("Phase practice"), "Opening");
            var catalog = await("Standard starting position");
            if (!saved) {
                int field = event(catalog.data(), "Search openings, ECO or moves");
                EventQueue.invokeAndWait(() -> runtime.send(field, "Italian Game"));
                catalog = await("Italian Game");
            } else {
                assertTrue(catalog.data().toString().contains("Pinned"));
            }
            click(runtime, catalog, "Italian Game");
            if (!saved) click(runtime, await("Pin opening"), "Pin opening");
            assertTrue(await("Unpin").data().toString().contains("C50"));
            assertTrue(errors.toString(), errors.isEmpty());
        } finally {
            controller.close();
            platform.shutdown();
        }
    }

    @Test public void searchSettingsAndStartPhase() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        var platform = new Windows(temp.newFolder("phase").toPath(), Path.of("."));
        SettingsCheck.seedQueue(platform);
        var active = new java.util.concurrent.atomic.AtomicReference<Workspace>();
        var controller = new TrainingController(platform, state -> active.get().update(state));
        try (var launcher = new Lute.Launcher();
             var runtime = new Workspace(new Bindings(controller, true), launcher, frames::add, errors::add)) {
            active.set(runtime);
            var bundle = FeatureBundle.load(DesktopFeatures.packaged());
            EventQueue.invokeAndWait(() -> {
                runtime.update(new TrainingController.Home("", 1, controller.practice.recall.getDeck(), null, null));
                runtime.load(bundle);
            });
            click(runtime, await("Play Standard"), "Settings");
            var settings = await("Search settings");
            int search = event(settings.data(), "Search settings");
            EventQueue.invokeAndWait(() -> runtime.send(search, "NoMatch999"));
            var empty = await("No settings found");
            EventQueue.invokeAndWait(() -> runtime.send(event(empty.data(), "Search settings"), "bATter"));
            var result = await("Clear search");
            assertTrue(result.data().toString().contains("Survival / Generation"));
            click(runtime, result, "Only while charging");
            var target = await("reveal=true");
            assertTrue(target.data().toString().contains("Generation/Only while charging"));
            click(runtime, target, "Save settings");
            click(runtime, await("Play Standard"), "Survive");
            var menu = await("Phase practice");
            for (String option : List.of("From a game", "From a position", "Opening", "Middlegame", "Endgame"))
                assertTrue(option, event(menu.data(), option) > 0);
            click(runtime, menu, "Opening");
            var catalog = await("Standard starting position");
            assertTrue(event(catalog.data(), "Search openings, ECO or moves") > 0);
            click(runtime, catalog, "Standard starting position");
            var opening = await("Reach the middlegame");
            assertFalse(opening.data().toString().contains("Survival target"));
            click(runtime, opening, "Done");
            await("Phase practice");
            assertTrue(errors.toString(), errors.isEmpty());
        } finally {
            controller.close();
            platform.shutdown();
        }
    }

    @Test public void removeFromSurvivalQueue() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        var platform = new Windows(temp.newFolder("queue").toPath(), Path.of("."));
        SettingsCheck.seedQueue(platform);
        var active = new java.util.concurrent.atomic.AtomicReference<Workspace>();
        var controller = new TrainingController(platform, state -> active.get().update(state));
        try (var launcher = new Lute.Launcher();
             var runtime = new Workspace(new Bindings(controller, true), launcher, frames::add, errors::add)) {
            active.set(runtime);
            var bundle = FeatureBundle.load(DesktopFeatures.packaged());
            EventQueue.invokeAndWait(() -> {
                runtime.update(new TrainingController.Home("", 1, controller.practice.recall.getDeck(), null, null));
                runtime.load(bundle);
            });
            click(runtime, await("Play Standard"), "Survival queue");
            click(runtime, await("Queued board"), "Remove from queue");
            click(runtime, await("No positions queued"), "Survival queue");
            await("0 positions to train");
            assertTrue(errors.toString(), errors.isEmpty());
        } finally {
            controller.close();
            platform.shutdown();
        }
    }

    @Test public void drawingOnAnalysisDoesNotMovePieces() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        var platform = new Windows(temp.newFolder("store").toPath(), Path.of("."));
        var active = new java.util.concurrent.atomic.AtomicReference<Workspace>();
        var controller = new TrainingController(platform, state -> active.get().update(state));
        var sdk = new Bindings(controller, true);
        var bundle = FeatureBundle.load(DesktopFeatures.packaged());
        try (var launcher = new Lute.Launcher();
             var runtime = new Workspace(sdk, launcher, frames::add, errors::add)) {
            active.set(runtime);
            EventQueue.invokeAndWait(() -> {
                runtime.update(new TrainingController.Home("", 3, controller.practice.recall.getDeck(), null, null));
                runtime.load(bundle);
            });
            click(runtime, await("Play Standard"), "Analysis");
            var start = await("Starting position");
            var arrow = Map.of("from", 52, "to", 36);
            sendBoard(runtime, start, "annotate", arrow);
            var drawn = await("kind=arrow");
            assertTrue(drawn.data().toString().contains("Starting position"));
            sendBoard(runtime, drawn, "annotate", arrow);
            var erased = await("Starting position");
            assertFalse(erased.data().toString().contains("kind=arrow"));
            sendBoard(runtime, erased, "annotate", Map.of("from", 36, "to", 36));
            sendBoard(runtime, await("kind=ring"), "tap", 52);
            var selected = await("selected=52");
            assertTrue(selected.data().toString().contains("kind=ring"));
            sendBoard(runtime, selected, "tap", 36);
            assertFalse(await("e2e4").data().toString().contains("kind=ring"));
            assertTrue(errors.toString(), errors.isEmpty());
        } finally {
            controller.close();
            platform.shutdown();
        }
    }

    private static void sendBoard(Workspace runtime, Workspace.Frame frame, String action, Object value) throws Exception {
        var board = (Map<?, ?>) frame.data().get("board");
        EventQueue.invokeAndWait(() -> runtime.send(((Number) board.get(action)).intValue(), value));
    }

    @Test public void loadingAndReloadDeliverTheRequestedRouteOnce() throws Exception {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        var platform = new Windows(temp.newFolder("store").toPath(), Path.of("."));
        var active = new java.util.concurrent.atomic.AtomicReference<Workspace>();
        var controller = new TrainingController(platform, state -> active.get().update(state));
        var sdk = new Bindings(controller, true);
        var bundle = FeatureBundle.load(DesktopFeatures.packaged());
        try (var launcher = new Lute.Launcher();
             var runtime = new Workspace(sdk, launcher, frames::add, errors::add)) {
            active.set(runtime);
            EventQueue.invokeAndWait(() -> {
                runtime.update(new TrainingController.Home("", 3, controller.practice.recall.getDeck(), null, null));
                runtime.load(bundle);
            });
            var home = await("Play Standard");
            EventQueue.invokeAndWait(() -> {
                runtime.send(event(home.data(), "Play modes"), null);
                runtime.load(bundle);
            });
            await("Fischer Random");
            var modes = await("Fischer Random");
            click(runtime, modes, "Reduced Material");
            click(runtime, await("Play weakest combination"), "Play weakest combination");
            var weakest = await("Review game");
            assertTrue(weakest.data().toString().contains("Kings and pawns"));
            assertTrue(weakest.data().toString().contains("fewer pieces than the other tied combinations"));
            click(runtime, weakest, "Review game");
            var review = await("Start rated game");
            EventQueue.invokeAndWait(() -> runtime.send(((Number) review.data().get("back")).intValue(), null));
            click(runtime, await("Fischer Random"), "Custom Positions");
            click(runtime, await("Set up"), "Set up");
            var editor = await("Options");
            assertNotNull(((Map<?, ?>) editor.data().get("board")).get("position"));
            EventQueue.invokeAndWait(() -> runtime.send(((Number) editor.data().get("back")).intValue(), null));
            var custom = await("Set up");
            assertEquals("custom", custom.data().get("page"));
            EventQueue.invokeAndWait(() -> runtime.send(((Number) custom.data().get("back")).intValue(), null));
            await("Fischer Random");
            var changed = withPracticeModeAndShortcut(unpack());
            EventQueue.invokeAndWait(() -> runtime.load(changed));
            click(runtime, await("Black practice"), "Black practice");
            var setup = await("The bot moves first.");
            assertEquals("match", setup.data().get("page"));
            assertTrue(setup.data().toString().contains("Start unrated game"));
            assertTrue(setup.data().toString().contains("Black practice"));
            EventQueue.invokeAndWait(() -> runtime.send(((Number) setup.data().get("back")).intValue(), null));
            click(runtime, await("Set up position"), "Set up position");
            assertEquals("editor", await("Use position").data().get("page"));
            assertTrue(errors.toString(), errors.isEmpty());
        } finally {
            controller.close();
            platform.shutdown();
        }
    }

    // Recompose the existing editor action and mode template in the temporary workspace only.
    private static FeatureBundle withPracticeModeAndShortcut(Path root) throws Exception {
        Path modes = root.resolve("features/play/modes.luau");
        var source = Files.readAllLines(root.resolve("features/play/sources.luau"));
        String binding = source.stream().filter(s -> s.contains("@minnow/editor")).findFirst().orElseThrow();
        String action = source.stream().filter(s -> s.contains("Editor.fresh")).findFirst().orElseThrow();
        var lines = new ArrayList<>(Files.readAllLines(modes));
        int start = java.util.stream.IntStream.range(0, lines.size())
                .filter(i -> lines.get(i).contains("Custom Positions")).findFirst().orElseThrow();
        String end = lines.stream().skip(start + 1L).filter(s -> s.startsWith("    end)")).findFirst().orElseThrow();
        lines.addAll(start, List.of(lines.get(start).replace("Custom Positions", "Set up position")
                .replace("From your library or board editor", "Open the board editor"), action, end));
        int standard = java.util.stream.IntStream.range(0, lines.size())
                .filter(i -> lines.get(i).contains("From the starting position")).findFirst().orElseThrow();
        var mode = lines.get(standard).replace("Standard", "Black practice")
                .replace("From the starting position", "Unrated as Black");
        var policy = lines.get(standard + 1).replace("Standard", "Black practice")
                .replace("white", "black").replace("true", "false");
        lines.addAll(standard, List.of(mode, policy, end));
        lines.add(1, binding);
        Files.write(modes, lines);
        return FeatureBundle.load(
                new java.io.ByteArrayInputStream(DesktopFeatures.snapshot(root)));
    }

    private static void click(Workspace runtime, Workspace.Frame frame, String label) throws Exception {
        int id = event(frame.data(), label);
        assertTrue(label, id > 0);
        EventQueue.invokeAndWait(() -> runtime.send(id, null));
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
        if (label.equals(node.get("second"))) return ((Number) node.get("other")).intValue();
        if (("Frozen".equals(label) || "From games".equals(label) || "Collections".equals(label)) && node.get("options") instanceof List<?> options && options.contains(label)) return ((Number) node.get("event")).intValue();
        if (label.equals(node.get("text")) && node.get("event") instanceof Number) return ((Number) node.get("event")).intValue();
        if (node.get("children") instanceof List<?> children) for (Object child : children) {
            int event = event((Map<?,?>) child, label);
            if (event != 0) return event;
        }
        return 0;
    }
}
