package io.github.theonx.rooklogs.discord.send;

import io.github.theonx.rooklogs.config.WebhookAddress;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.database.WebhookLimits.Limit;
import java.io.IOException;
import java.time.Duration;
import java.util.Optional;
import java.util.function.Consumer;

/** Sends the posts of one webhook in their order, on a thread of its own. Files follow on another one. */
public final class Webhook {

    private static final int MAX_WAITING = 100;

    private final WebhookAddress address;
    private final Sender sender;
    private final FileThread files;
    private final Log log;
    private final PostQueue queue = new PostQueue(MAX_WAITING);
    private final Thread thread;

    private volatile boolean isOff;
    private volatile boolean isFailing;

    Webhook(WebhookAddress address, Sender sender, UploadLimit limit, Log log) {
        this.address = address;
        this.sender = sender;
        this.files = new FileThread(this, address, sender, limit, log);
        this.log = log;
        this.thread = Thread.ofPlatform().name("RookLogs " + address).daemon().unstarted(this::run);
    }

    void start() {
        thread.start();
        files.start();
    }

    public void send(Post post) {
        if (isOff) {
            post.dropped();
        } else {
            queue.add(post);
        }
    }

    /** Whether Discord refused it, which ends all posts until the next reload. */
    public boolean isOff() {
        return isOff;
    }

    public Optional<Limit> uploadLimit() {
        return files.limit();
    }

    /** Finds out how large a file Discord takes, with files that are deleted at once. False: it runs already. */
    public boolean check(Consumer<Optional<Limit>> result) {
        return !isOff && files.check(result);
    }

    void turnOn() {
        isOff = false;
    }

    private void run() {
        try {
            for (Post post = queue.take(); post != null; post = queue.take()) {
                send(post, post.content());
                logDropped();
            }
        } catch (InterruptedException _) {
            // the server stops and does not wait any longer
        }
    }

    private void send(Post post, Content content) throws InterruptedException {
        try {
            if (deliver(post, content) && post.upload() != null) {
                files.add(post, post.upload());
                return;
            }
        } catch (UnsurePostException failure) {
            log.error().accept("A post to " + address + " may be missing: " + failure.getMessage());
        } catch (IOException failure) {
            unreachable(failure);
        } catch (RuntimeException failure) {
            log.error().accept("Failed to post to " + address + ": " + failure);
        }
        post.dropped();
    }

    private boolean deliver(Post post, Content content) throws IOException, InterruptedException {
        Message message = post.message();
        String id = message.id();
        Answer answer = sender.send(id == null
                ? Request.post(address, content.of(message), post.roles())
                : Request.edit(address, id, content.of(message)));
        if (id != null && answer.isMessageDeleted()) {
            message.deleted();
            return content.alone() != null && deliver(post, content);
        }
        if (!isTaken(answer)) {
            return false;
        }
        if (id == null) {
            answer.messageId().ifPresent(sent -> message.sent(sent, content.alone() != null));
        }
        return true;
    }

    boolean isTaken(Answer answer) {
        if (answer.isSuccess()) {
            isFailing = false;
            return true;
        }
        if (answer.isWebhookGone()) {
            turnOff(answer);
        } else {
            log.error().accept("Failed to post to " + address + ": " + answer.reason());
        }
        return false;
    }

    // Discord blocks the address of a server that goes on with a webhook it refuses
    private synchronized void turnOff(Answer answer) {
        if (!isOff) {
            isOff = true;
            queue.clear();
            log.error().accept("Failed to post to " + address + ": Discord answered " + answer.status()
                    + ", so it is off until /ac logs reload");
        }
    }

    void unreachable(IOException failure) {
        if (!isFailing) {
            isFailing = true;
            log.error().accept("Failed to reach " + address + ": " + failure.getMessage());
        }
    }

    private void logDropped() {
        long dropped = queue.takeDropped();
        if (dropped > 0) {
            log.error().accept("Dropped " + dropped + " posts to " + address + ", since too many were waiting");
        }
    }

    /** Sends what waits, but no files. */
    void close(Duration longest) throws InterruptedException {
        files.stop();
        queue.close();
        thread.join(longest);
        thread.interrupt();
        files.logLost();
        queue.clear();
        long lost = queue.takeDropped();
        if (lost > 0 && !isOff) {
            log.error().accept("Dropped " + lost + " posts to " + address + ", since the server stopped");
        }
    }
}
