package io.github.theonx.rooklogs.discord.send;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import org.jspecify.annotations.Nullable;

final class PostQueue {

    private final Deque<Post> posts = new ArrayDeque<>();
    private final int max;
    private long dropped;
    private boolean isClosed;

    PostQueue(int max) {
        this.max = max;
    }

    synchronized void add(Post post) {
        posts.addLast(post);
        if (posts.size() > max) {
            // the first of the least important ones, which is the oldest
            Post least = posts.stream().min(Comparator.comparing(Post::importance)).orElseThrow();
            posts.remove(least);
            least.dropped();
            dropped++;
        }
        notifyAll();
    }

    /** Waits for the next one. Null once it is closed and empty. */
    synchronized @Nullable Post take() throws InterruptedException {
        while (posts.isEmpty()) {
            if (isClosed) {
                return null;
            }
            wait();
        }
        return posts.removeFirst();
    }

    synchronized void close() {
        isClosed = true;
        notifyAll();
    }

    synchronized void clear() {
        dropped += posts.size();
        posts.forEach(Post::dropped);
        posts.clear();
    }

    synchronized long takeDropped() {
        long count = dropped;
        dropped = 0;
        return count;
    }
}
