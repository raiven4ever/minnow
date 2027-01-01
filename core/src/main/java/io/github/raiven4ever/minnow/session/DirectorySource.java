package io.github.raiven4ever.minnow.session;

import java.io.InputStream;
import java.io.IOException;
import java.util.List;

public interface DirectorySource {
    record File(String path, String version, Reader reader) {}
    interface Reader { InputStream open() throws IOException; }
    List<File> files(String directory, boolean recursive) throws IOException;
}
