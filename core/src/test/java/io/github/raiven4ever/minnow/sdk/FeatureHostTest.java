package io.github.raiven4ever.minnow.sdk;

import static org.junit.Assert.*;
import io.github.raiven4ever.minnow.training.RecallOptions.Key;
import io.github.raiven4ever.minnow.training.RecallOptions.Section;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Test;

/** Exercise the SDK wire boundary independently of the feature sources or Android. */
public class FeatureHostTest {
    private static final String OVERVIEW = "0overview\nT\nS\nH\nDUE\nLEARNING\nNEW\nheld\nready\ndetail\nwait\nnext"
            + "\nlimited\ndetail\nempty\ndetail\nUNDO\nBROWSE\nPRIMARY\nlink\ndetail\nundo\nstudy\nlibrary";
    private static final String LIMITS = "0section\nLIMITS\nHint\nREVIEWS\nNEW\nIGNORE\nNEW_TODAY\nREVIEWS_TODAY";
    private static final String ORDER = "0section\nORDER\nHint\nSORT\nFRESH\nINTERDAY\nMIX";
    private final Queue<Runnable> worker = new ArrayDeque<>();
    private final Queue<Runnable> main = new ArrayDeque<>();
    private final List<FeatureBundle> shown = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();

    private static void add(ZipOutputStream zip, String name, String value) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static InputStream archive(String overview, String limits) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            add(zip, "sdk/UI.luau", "SDK");
            add(zip, "features/recall/overview.luau", overview);
            add(zip, "features/recall/settings/a.luau", limits);
            add(zip, "features/recall/settings/b.luau", ORDER);
            for (Section section : Section.values()) {
                if (section == Section.ORDER || section == Section.LIMITS) continue;
                StringBuilder fields = new StringBuilder("0section\n" + section + "\nHint");
                for (Key key : Key.values()) if (key.section == section) fields.append('\n').append(key);
                add(zip, "features/recall/settings/" + section + ".luau", fields.toString());
            }
            for (String name : Screens.names())
                add(zip, "features/" + name + ".luau", "0screen\nspace\n0");
        }
        return new ByteArrayInputStream(buffer.toByteArray());
    }

    private static final FeatureBundle.Interpreter ECHO = (sdk, module) -> {
        assertEquals("SDK", new String(sdk, StandardCharsets.UTF_8));
        return module;
    };

    private static FeatureBundle parse(String overview, String limits) throws IOException {
        return FeatureBundle.load(archive(overview, limits), ECHO);
    }

    @Test public void orderedFieldsAndActionBindingsAreImmutable() throws IOException {
        FeatureBundle bundle = parse(OVERVIEW, LIMITS);
        List<Key> fields = bundle.fields(Section.LIMITS).keys();
        assertEquals(Key.REVIEWS, fields.get(0));
        assertEquals(Key.SORT, bundle.fields(Section.ORDER).keys().get(0));
        assertEquals(Overview.Action.UNDO, bundle.overview().actions.get(0));
        assertEquals(Overview.Count.DUE, bundle.overview().counts.get(0));
        assertThrows(UnsupportedOperationException.class, fields::clear);
        assertThrows(UnsupportedOperationException.class, bundle.overview().actions::clear);
    }

    @Test public void rejectUnknownRepeatedMissingAndCrossSectionFields() {
        for (String invalid : Arrays.asList("UNKNOWN", "NEW", "SORT", "", "  ")) {
            IOException error = assertThrows(IOException.class,
                    () -> parse(OVERVIEW, LIMITS.replace("REVIEWS\n", invalid + "\n")));
            assertTrue(error.getMessage().contains("settings/a.luau"));
        }
        assertThrows(IOException.class, () -> parse(OVERVIEW, LIMITS.replace("REVIEWS\n", "")));
        assertThrows(IOException.class, () -> parse(OVERVIEW, ORDER));
    }

    @Test public void malformedBindingsAreAttributedToTheModule() {
        for (String invalid : Arrays.asList("1timeout", "", "0overview", OVERVIEW.replace("DUE", "NEW"),
                OVERVIEW.replace("PRIMARY", "DELETE"), OVERVIEW.replace("ready", "a\tb"))) {
            IOException error = assertThrows(IOException.class, () -> parse(invalid, LIMITS));
            assertTrue(error.getMessage().contains("overview.luau"));
        }
    }

    @Test public void invalidBundleCannotReplaceLastGoodAndNextLoadRecovers() {
        try (FeatureHost host = new FeatureHost(worker::add, main::add, ECHO, shown::add, errors::add)) {
            load(host, OVERVIEW);
            FeatureBundle good = shown.get(0);
            load(host, "1syntax error");
            assertEquals(1, shown.size());
            assertSame(good, shown.get(0));
            assertTrue(errors.get(0).contains("syntax error"));
            load(host, OVERVIEW);
            assertEquals(2, shown.size());
        }
    }

    private void load(FeatureHost host, String overview) {
        host.load(() -> archive(overview, LIMITS));
        worker.remove().run();
        main.remove().run();
    }

    @Test public void newerGenerationAndCloseDiscardQueuedResults() {
        Runnable afterClose;
        try (FeatureHost active = new FeatureHost(worker::add, main::add, ECHO, shown::add, errors::add)) {
            afterClose = () -> active.load(() -> archive(OVERVIEW, LIMITS));
            active.load(() -> archive(OVERVIEW, LIMITS));
            worker.remove().run();
            active.load(() -> archive("1late failure", LIMITS));
            main.remove().run();
            assertTrue(shown.isEmpty());
            worker.remove().run();
        }
        main.remove().run();
        assertTrue(errors.isEmpty());
        afterClose.run();
        assertTrue(worker.isEmpty());
    }

    @Test public void nativeLoadFailureAndCorruptArchiveRecover() {
        try (FeatureHost host = new FeatureHost(worker::add, main::add,
                (sdk, module) -> { throw new UnsatisfiedLinkError("unavailable"); }, shown::add, errors::add)) {
            load(host, OVERVIEW);
            assertTrue(errors.get(0).contains("unavailable"));
            assertTrue(shown.isEmpty());
        }
        assertThrows(IOException.class, () -> FeatureBundle.load(
                new ByteArrayInputStream(new byte[0]), ECHO));
        assertThrows(IOException.class, () -> parse("a".repeat(65537), LIMITS));
    }

}
