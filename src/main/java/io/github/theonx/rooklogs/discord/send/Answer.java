package io.github.theonx.rooklogs.discord.send;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.net.http.HttpHeaders;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

record Answer(int status, HttpHeaders headers, String body) {

    private static final int UNKNOWN_MESSAGE = 10_008;
    private static final int LONGEST_REASON = 300;
    private static final Duration DEFAULT_WAIT = Duration.ofSeconds(5);

    static Answer of(HttpResponse<String> response) {
        return new Answer(response.statusCode(), response.headers(), response.body());
    }

    boolean isSuccess() {
        return status / 100 == 2;
    }

    boolean isRateLimited() {
        return status == 429;
    }

    boolean isDiscordsFault() {
        return status / 100 == 5;
    }

    boolean isTimeout() {
        return status == 504;
    }

    boolean isTooLarge() {
        return status == 413;
    }

    boolean isMessageDeleted() {
        return status == 404 && number("code").orElse(0.0) == UNKNOWN_MESSAGE;
    }

    boolean isWebhookGone() {
        return status == 401 || status == 403 || status == 404;
    }

    Optional<String> messageId() {
        return value("id").map(JsonElement::getAsString);
    }

    Optional<Duration> after(String header) {
        return headers.firstValue(header).flatMap(Answer::seconds);
    }

    Duration retryAfter() {
        return number("retry_after").map(Answer::duration).or(() -> after("Retry-After")).orElse(DEFAULT_WAIT);
    }

    String reason() {
        return status + " " + body.substring(0, Math.min(LONGEST_REASON, body.length()));
    }

    private Optional<Double> number(String key) {
        return value(key).filter(value -> value.getAsJsonPrimitive().isNumber()).map(JsonElement::getAsDouble);
    }

    private Optional<JsonElement> value(String key) {
        try {
            return JsonParser.parseString(body) instanceof JsonObject json
                    ? Optional.ofNullable(json.get(key)).filter(JsonElement::isJsonPrimitive)
                    : Optional.empty();
        } catch (JsonParseException _) {
            return Optional.empty();
        }
    }

    private static Optional<Duration> seconds(String text) {
        try {
            return Optional.of(duration(Double.parseDouble(text)));
        } catch (NumberFormatException _) {
            return Optional.empty();
        }
    }

    private static Duration duration(double seconds) {
        return Duration.ofMillis((long) Math.ceil(seconds * 1_000));
    }
}
