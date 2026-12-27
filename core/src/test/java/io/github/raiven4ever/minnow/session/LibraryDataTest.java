package io.github.raiven4ever.minnow.session;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LibraryDataTest {
    private static Library.Item row(long id, String name, boolean game, boolean trash) {
        return new Library.Item(id, name, game, "", "", trash ? 1 : 0, List.of("study"), 0);
    }

    @Test public void filteredIdsResolveInOriginalCatalogWithGapsAndDeletedItems() {
        var catalog = new Library.Data(List.of(row(17, "Zed", true, false), row(14, "alpha", false, false),
                row(8, "Hidden", true, true), row(1, "Bravo", true, false)), List.of("study"));
        assertEquals(List.of("17", "1"), catalog.query("games", "Added", null));
        assertEquals(List.of("14"), catalog.query("positions", "Name", null));
        assertEquals(List.of("14", "1", "17"), catalog.query("folder", "Name", "study"));
        assertEquals(List.of("8"), catalog.query("trash", null, null));
        assertEquals(List.of("17", "14", "1"), catalog.query("all", null, null));
        for (var item : catalog.items()) assertSame(item, catalog.find(item.id()));
        assertNull(catalog.find(16));
        assertNull(catalog.find(0));
        assertNull(Library.Data.EMPTY.find(1));
    }
}
