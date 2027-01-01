package io.github.theonx.rooklogs.discord;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** Keeps a recording until it is sent, as Rook may delete its own file before. */
final class UploadFolder {

    private final Path folder;

    UploadFolder(Path folder) {
        this.folder = folder;
    }

    Path keep(Path file) throws IOException {
        Files.createDirectories(folder);
        Path kept = folder.resolve(UUID.randomUUID() + ".rook");
        try {
            return Files.createLink(kept, file);
        } catch (FileSystemException | UnsupportedOperationException _) {
            // on another disk
            return Files.copy(file, kept);
        }
    }

    void clear() throws IOException {
        if (Files.notExists(folder)) {
            return;
        }
        List<Path> left;
        try (Stream<Path> files = Files.list(folder)) {
            left = files.toList();
        }
        for (Path file : left) {
            Files.delete(file);
        }
    }
}
