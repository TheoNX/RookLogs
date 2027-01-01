package io.github.theonx.rooklogs.discord.send;

import com.google.gson.JsonArray;
import io.github.theonx.rooklogs.config.WebhookAddress;
import io.github.theonx.rooklogs.database.Log;
import io.github.theonx.rooklogs.database.WebhookLimits.Limit;
import io.github.theonx.rooklogs.discord.post.Components;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Adds files to posts that are on Discord already, so that an upload of a minute never holds up a ban. */
final class FileThread {

    private static final long MIB = 1024 * 1024;
    private static final Duration LONGEST_STOP = Duration.ofSeconds(1);

    @FunctionalInterface
    private interface Job {
        void run() throws IOException, InterruptedException;

        default void dropped() {}
    }

    private final class UploadJob implements Job {

        private final Message message;
        private final Upload upload;

        UploadJob(Message message, Upload upload) {
            this.message = message;
            this.upload = upload;
        }

        @Override
        public void run() throws IOException, InterruptedException {
            try {
                add(message, upload);
            } catch (IOException | InterruptedException failure) {
                if (isStopped) {
                    lost.incrementAndGet();
                }
                throw failure;
            } finally {
                upload.delete();
            }
        }

        @Override
        public void dropped() {
            lost.incrementAndGet();
            upload.delete();
        }
    }

    private final Webhook webhook;
    private final WebhookAddress address;
    private final Sender sender;
    private final UploadLimit limit;
    private final BlockingQueue<Job> jobs = new LinkedBlockingQueue<>();
    private final AtomicInteger lost = new AtomicInteger();
    private final AtomicBoolean isChecking = new AtomicBoolean();
    private final Log log;
    private final Thread thread;

    private volatile boolean isStopped;

    FileThread(Webhook webhook, WebhookAddress address, Sender sender, UploadLimit limit, Log log) {
        this.webhook = webhook;
        this.address = address;
        this.sender = sender;
        this.limit = limit;
        this.log = log;
        this.thread = Thread.ofPlatform().name("RookLogs files of " + address).daemon().unstarted(this::run);
    }

    void start() {
        thread.start();
    }

    /** Gives up what is left, which is in Rook's storage. */
    synchronized void stop() {
        isStopped = true;
        jobs.forEach(Job::dropped);
        jobs.clear();
        thread.interrupt();
    }

    void logLost() throws InterruptedException {
        thread.join(LONGEST_STOP);
        int count = lost.getAndSet(0);
        if (count > 0) {
            log.error().accept("Gave up the files of " + count + " recordings for " + address + ", since it was closed");
        }
    }

    Optional<Limit> limit() {
        return limit.known();
    }

    void add(Post post, Upload upload) {
        add(new UploadJob(post.message(), upload));
    }

    private synchronized void add(Job job) {
        if (isStopped) {
            job.dropped();
        } else {
            jobs.add(job);
        }
    }

    boolean check(Consumer<Optional<Limit>> result) {
        if (!isChecking.compareAndSet(false, true)) {
            return false;
        }
        add(() -> {
            Optional<Limit> learned = Optional.empty();
            try {
                learned = findLimit();
            } finally {
                isChecking.set(false);
                result.accept(learned);
            }
        });
        return true;
    }

    private void run() {
        try {
            while (!isStopped) {
                run(jobs.take());
            }
        } catch (InterruptedException _) {
            // only stop() interrupts it
        }
    }

    private void run(Job job) throws InterruptedException {
        try {
            job.run();
        } catch (IOException failure) {
            if (!isStopped) {
                webhook.unreachable(failure);
            }
        } catch (RuntimeException failure) {
            log.error().accept("Failed to send a file to " + address + ": " + failure);
        }
    }

    private void add(Message message, Upload upload) throws IOException, InterruptedException {
        String id = message.id();
        if (id == null || webhook.isOff()) {
            return;
        }
        if (!limit.allows(upload.bytes())) {
            edited(sender.send(Request.edit(address, id, upload.tooLarge().of(message))));
            return;
        }
        Answer answer = sender.send(Request.edit(address, id, upload.withFile().of(message))
                .with(Attachment.of(upload.file(), upload.name())));
        if (answer.isTooLarge()) {
            limit.refused(upload.bytes());
            edited(sender.send(Request.edit(address, id, upload.tooLarge().of(message))));
        } else {
            edited(answer);
        }
    }

    // a post that staff deleted says nothing about the webhook
    private void edited(Answer answer) {
        if (!answer.isMessageDeleted()) {
            webhook.isTaken(answer);
        }
    }

    private Optional<Limit> findLimit() throws IOException, InterruptedException {
        long largest = UploadLimit.LOWEST;
        for (long next : List.of(UploadLimit.MIDDLE, UploadLimit.HIGHEST)) {
            Answer answer = sendTestFile(largest + MIB);
            if (answer.isTooLarge()) {
                break;
            }
            if (!webhook.isTaken(answer)) {
                return Optional.empty();
            }
            largest = next;
        }
        limit.learned(largest);
        return limit.known();
    }

    private Answer sendTestFile(long bytes) throws IOException, InterruptedException {
        String name = "rooklogs-test.bin";
        JsonArray components = Components.list(
                Components.text("-# RookLogs tests how large a file may be. This is deleted at once."),
                Components.file(name));
        Answer answer = sender.send(Request.post(address, components, List.of()).with(Attachment.zeros(name, bytes)));
        Optional<String> id = answer.isSuccess() ? answer.messageId() : Optional.empty();
        if (id.isPresent()) {
            sender.send(Request.delete(address, id.get()));
        }
        return answer;
    }
}
