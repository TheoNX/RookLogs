package io.github.theonx.rooklogs.message;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MessageFileTest {

    @TempDir
    Path folder;

    private final List<String> errors = new ArrayList<>();

    private String busyWith(String file) throws Exception {
        Files.writeString(folder.resolve("messages.yml"), file);
        return PlainTextComponentSerializer.plainText()
                .serialize(MessageFile.read(folder, errors::add).get("error.busy"));
    }

    @Test
    void anOldColourCodeIsNamedAndTheDefaultUsed() throws Exception {
        assertEquals("♜ Logs » Wait", busyWith("prefix: '§6Logs'\nerror:\n  busy: '<prefix>Wait'\n"));
        assertEquals(1, errors.size(), errors::toString);
        assertTrue(errors.getFirst().contains("prefix of messages.yml"), errors::toString);
    }

    @Test
    void thePolarListHasItsOwnColoursAndFollowsAReload() throws Exception {
        Messages messages = MessageFile.read(folder, errors::add);
        Messages polar = messages.ofPolar();
        assertTrue(tags(polar.get("error.busy")).toLowerCase().contains("#6ea2e2"));
        assertFalse(tags(messages.get("error.busy")).toLowerCase().contains("#6ea2e2"));

        Files.writeString(folder.resolve("messages.yml"), "error:\n  busy: 'Wait'\n");
        messages.changeTo(MessageFile.read(folder, errors::add));
        assertEquals("Wait", PlainTextComponentSerializer.plainText().serialize(polar.get("error.busy")));
    }

    private static String tags(Component text) {
        return MiniMessage.miniMessage().serialize(text);
    }

    @Test
    void aDamagedFileUsesTheDefaults() throws Exception {
        assertTrue(busyWith("prefix: 'x\n").contains("Too many searches"));
        assertEquals(1, errors.size(), errors::toString);
    }
}
