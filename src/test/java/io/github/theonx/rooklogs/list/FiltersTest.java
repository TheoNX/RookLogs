package io.github.theonx.rooklogs.list;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.theonx.rooklogs.database.read.EntryFilter;
import io.github.theonx.rooklogs.entry.Side;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FiltersTest {

    private static final long NOW = Duration.ofDays(1_000).toMillis();

    @Test
    void everyFilterIsRead() throws InvalidFilterException {
        Filters filters = Filters.parse(
                "from:Rook check:\"Attack (Reach)\" time:14d-7d server:lobby level:2.5 type:ban,FLAG flags:all 3");
        assertEquals(Optional.of(Side.ROOK), filters.side());
        assertEquals(3, filters.page());
        assertEquals(
                new EntryFilter(
                        "Attack (Reach)", "lobby", Set.of("ban", "flag"), 2.5, NOW - Duration.ofDays(14).toMillis(),
                        NOW - Duration.ofDays(7).toMillis(), false),
                filters.entryFilter(NOW));
    }

    @Test
    void withoutFiltersOnlyAlertsAreShown() throws InvalidFilterException {
        assertEquals(new EntryFilter("", "", Set.of(), null, null, null, true), Filters.parse("").entryFilter(NOW));
    }

    @Test
    void theTextOfAButtonIsReadBackAsTheSame() throws InvalidFilterException {
        Filters filters = Filters.parse("type:ban check:\"Fake Lag\" 4");
        assertEquals(filters, Filters.parse(filters.text()));
        for (String name : new String[] {"Speed \"B\"", "a\\", "\\\" x", "a\tb"}) {
            Filters quoted = Filters.NONE.with(FilterKey.CHECK, name);
            assertEquals(quoted, Filters.parse(quoted.text()));
        }
        assertEquals("check:Fly type:ban", filters.with(FilterKey.CHECK, "Fly").text());
        assertEquals("type:ban 5", filters.without(FilterKey.CHECK).atPage(5).text());
    }

    @Test
    void verboseStaysInEveryButton() throws InvalidFilterException {
        Filters filters = Filters.parse("check:Fly -v 2");
        assertTrue(filters.isVerbose());
        assertEquals("check:Fly -v 2", filters.text());
        assertEquals("check:Fly type:ban -v", filters.with(FilterKey.TYPE, "ban").text());
        assertTrue(filters.atPage(3).isVerbose());
    }

    @ParameterizedTest
    @ValueSource(strings = {"reach", "0", "99999", "foo:bar"})
    void anUnknownWordIsAnError(String text) {
        assertTrue(assertThrows(InvalidFilterException.class, () -> Filters.parse(text)).key().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "from:grim", "time:7", "time:1d-2d", "time:999999d", "level:x", "level:-1", "type:ban,foo", "type:ban,",
        "flags:none", "check:\" \"", "check:a check:b"
    })
    void aWrongValueIsAnError(String text) {
        assertTrue(assertThrows(InvalidFilterException.class, () -> Filters.parse(text)).key().isPresent());
    }
}
