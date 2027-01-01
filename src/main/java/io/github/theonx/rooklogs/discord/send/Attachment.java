package io.github.theonx.rooklogs.discord.send;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** A file of a post, which is streamed and never whole in memory. */
record Attachment(String name, long bytes, BodyPublisher content) {

    static Attachment of(Path file, String name) throws IOException {
        return new Attachment(name, Files.size(file), BodyPublishers.ofFile(file));
    }

    static Attachment zeros(String name, long bytes) {
        return new Attachment(name, bytes, BodyPublishers.fromPublisher(
                BodyPublishers.ofInputStream(() -> new Zeros(bytes)), bytes));
    }

    private static final class Zeros extends InputStream {

        private long left;

        Zeros(long bytes) {
            this.left = bytes;
        }

        @Override
        public int read() {
            return left-- > 0 ? 0 : -1;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) {
            if (left <= 0) {
                return -1;
            }
            int count = (int) Math.min(left, length);
            Arrays.fill(buffer, offset, offset + count, (byte) 0);
            left -= count;
            return count;
        }
    }
}
