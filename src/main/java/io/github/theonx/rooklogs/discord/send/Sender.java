package io.github.theonx.rooklogs.discord.send;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

/** Sends a request until Discord answers it for good. */
final class Sender {

    private static final int TRIES = 3;

    private final HttpClient http;
    private final RateLimits limits;
    private final Duration firstPause;

    Sender(HttpClient http, RateLimits limits, Duration firstPause) {
        this.http = http;
        this.limits = limits;
        this.firstPause = firstPause;
    }

    /** Fails once Discord could not be reached several times. */
    Answer send(Request request) throws IOException, InterruptedException {
        Duration pause = firstPause;
        for (int attempt = 1; ; attempt++) {
            String problem;
            boolean mayHaveArrived;
            try {
                Answer answer = sendWithinLimits(request);
                if (!answer.isDiscordsFault()) {
                    return answer;
                }
                problem = "it answered " + answer.status();
                mayHaveArrived = answer.isTimeout();
            } catch (IOException failure) {
                // its message may have the address
                problem = failure.getClass().getSimpleName();
                mayHaveArrived = failure instanceof HttpTimeoutException
                        && !(failure instanceof HttpConnectTimeoutException);
            }
            if (mayHaveArrived && request.isNewPost()) {
                throw new UnsurePostException(problem);
            }
            if (attempt == TRIES) {
                throw new IOException(problem);
            }
            Thread.sleep(pause);
            pause = pause.multipliedBy(4);
        }
    }

    private Answer sendWithinLimits(Request request) throws IOException, InterruptedException {
        while (true) {
            limits.acquire(request.route());
            Answer answer = Answer.of(http.send(request.http("RookLogs"), BodyHandlers.ofString()));
            limits.learn(request.route(), answer);
            if (!answer.isRateLimited()) {
                return answer;
            }
        }
    }
}
