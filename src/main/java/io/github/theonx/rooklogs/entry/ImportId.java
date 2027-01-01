package io.github.theonx.rooklogs.entry;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** The id of an imported entry, made from where it was. So an import that runs again finds what it stored before. */
public final class ImportId {

    private static final long MARK = 0x696d706fL << 32;
    private static final long MARKED = 0xffffffffL << 32;

    private ImportId() {}

    public static UUID of(String origin) {
        UUID hash = UUID.nameUUIDFromBytes(origin.getBytes(StandardCharsets.UTF_8));
        return new UUID(MARK | hash.getMostSignificantBits() & ~MARKED, hash.getLeastSignificantBits());
    }

    public static boolean isOne(UUID id) {
        return (id.getMostSignificantBits() & MARKED) == MARK;
    }
}
