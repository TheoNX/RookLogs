package io.github.theonx.rooklogs.discord.send;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** A file that is added to a post after its text, and deleted here once that is over. */
public record Upload(Path file, String name, long bytes, Content withFile, Content tooLarge) {

    void delete() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException _) {
            // the folder is emptied at the next start
        }
    }
}
