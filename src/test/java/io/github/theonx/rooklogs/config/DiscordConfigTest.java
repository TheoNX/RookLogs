package io.github.theonx.rooklogs.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DiscordConfigTest {

    private static final String URL = "https://discord.com/api/webhooks/123456789012345678/made-up_Token";

    @TempDir
    Path folder;

    private static DiscordConfig read(String alerts) throws InvalidConfigException {
        return DiscordConfig.read(YamlConfiguration.loadConfiguration(
                new StringReader("discord:\n  alerts:\n    " + alerts + "\n")));
    }

    @Test
    void theShippedConfigPostsNothing() throws Exception {
        Path file = folder.resolve("config.yml");
        Files.copy(getClass().getResourceAsStream("/config.yml"), file);
        DiscordConfig config = Config.read(file).discord();
        assertTrue(config.webhooks().isEmpty());
        assertEquals(PostConfig.Mode.AUTO, config.post(PostKind.ALERTS).mode());
    }

    @Test
    void onAndOffWorkWithoutQuotes() throws InvalidConfigException {
        assertEquals(PostConfig.Mode.ON, read("post: on").post(PostKind.ALERTS).mode());
        assertEquals(PostConfig.Mode.OFF, read("post: off").post(PostKind.ALERTS).mode());
        assertThrows(InvalidConfigException.class, () -> read("post: maybe"));
    }

    @Test
    void anAddressIsReadAndNeverShown() throws InvalidConfigException {
        WebhookAddress address = read("webhook: \"" + URL + "?thread_id=223456789012345678\"").webhooks().iterator().next();
        assertEquals(123456789012345678L, address.id());
        assertTrue(address.posts().toString().endsWith("&thread_id=223456789012345678"));
        assertFalse(address.toString().contains("made-up"));
        String wrong = assertThrows(InvalidConfigException.class, () -> read("webhook: \"" + URL + "/slack\"")).getMessage();
        assertFalse(wrong.contains("made-up"), wrong);
        assertThrows(InvalidConfigException.class, () -> read("webhook: \"https://example.com/api/webhooks/1/a\""));
    }
}
