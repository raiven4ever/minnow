package io.github.raiven4ever.minnow.android;

import android.content.ContentResolver;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import io.github.raiven4ever.minnow.session.DirectorySource;
import java.io.IOException;
import java.util.*;

final class MobileTree implements DirectorySource {
    private final ContentResolver resolver;
    MobileTree(ContentResolver resolver) { this.resolver = resolver; }

    @Override public List<File> files(String directory, boolean recursive) throws IOException {
        Uri root = Uri.parse(directory);
        var result = new ArrayList<File>();
        var folders = new ArrayDeque<String>();
        var visited = new HashSet<String>();
        folders.add(DocumentsContract.getTreeDocumentId(root));
        String[] projection = { Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE, Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE };
        while (!folders.isEmpty()) {
            String parent = folders.removeFirst();
            if (!visited.add(parent)) continue;
            var query = DocumentsContract.buildChildDocumentsUriUsingTree(root, parent);
            try (var rows = resolver.query(query, projection, null, null, null)) {
                if (rows == null) throw inaccessible();
                while (rows.moveToNext()) collect(root, recursive, result, folders, rows);
            }
        }
        return result;
    }

    private void collect(Uri root, boolean recursive, List<File> result, ArrayDeque<String> folders, android.database.Cursor rows) {
        String id = rows.getString(0);
        if (Document.MIME_TYPE_DIR.equals(rows.getString(1))) {
            if (recursive) folders.addLast(id);
        } else if (rows.getString(2).toLowerCase(Locale.ROOT).endsWith(".pgn")) {
            result.add(file(DocumentsContract.buildDocumentUriUsingTree(root, id), rows.getLong(3), rows.getLong(4)));
        }
    }

    private File file(Uri uri, long modified, long size) {
        return new File(uri.toString(), modified == 0 ? "" : modified + "/" + size, () -> {
            var stream = resolver.openInputStream(uri);
            if (stream == null) throw inaccessible();
            return stream;
        });
    }

    private static IOException inaccessible() { return new IOException("Choose the directory again to allow read access."); }
}
