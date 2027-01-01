package io.github.theonx.rooklogs.rook;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.theonx.rooklogs.config.PostKind;
import io.github.theonx.rooklogs.discord.RookPosts;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RookWebhooksTest {

    @TempDir
    Path folder;

    @Test
    void onlyAWebhookWithAnUrlCounts() throws Exception {
        assertEquals(new RookPosts(Set.of(), true), read());
        Files.writeString(folder.resolve("webhooks.yml"), """
                webhooks:
                  staff: { url: "https://discord.com/api/webhooks/123456789012345678/made-up" }
                  unfinished: { url: "https://discord.com/api/webhooks/your-id" }
                flags: { webhook: staff }
                punishments: { webhook: unfinished }
                recordings: { webhook: missing }
                """);
        Files.writeString(folder.resolve("storage.yml"), "type: s3\n");
        assertEquals(new RookPosts(Set.of(PostKind.ALERTS), false), read());
        Files.writeString(folder.resolve("storage.yml"), "type: \"${STORAGE}\"\n");
        assertEquals(new RookPosts(Set.of(PostKind.ALERTS), true), read());
    }

    @Test
    void aDamagedFileIsNeverQuoted() throws Exception {
        Files.writeString(folder.resolve("webhooks.yml"), "webhooks: { staff: { url: \"secret }\n");
        List<String> logged = new CopyOnWriteArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord line) {
                logged.add(line.getMessage() + line.getThrown());
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        Logger logger = Logger.getLogger("");
        logger.addHandler(handler);
        assertEquals(new RookPosts(Set.of(), true), read());
        logger.removeHandler(handler);
        assertEquals(List.of(), logged);
    }

    private RookPosts read() {
        return new RookWebhooks(folder, Map.of("STORAGE", "local")::get).read();
    }
}
