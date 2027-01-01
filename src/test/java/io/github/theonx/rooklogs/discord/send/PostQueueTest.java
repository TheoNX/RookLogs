package io.github.theonx.rooklogs.discord.send;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonArray;
import io.github.theonx.rooklogs.discord.send.Post.Importance;
import java.util.List;
import org.junit.jupiter.api.Test;

class PostQueueTest {

    private static Post post(Importance importance) {
        return new Post(importance, new Message(), Content.first(new JsonArray()), List.of(), null);
    }

    @Test
    void aFullQueueDropsTheOldestAlertAndNeverABanForIt() throws InterruptedException {
        PostQueue queue = new PostQueue(2);
        Post ban = post(Importance.BAN);
        Post another = post(Importance.BAN);
        queue.add(post(Importance.ALERT));
        queue.add(ban);
        queue.add(another);
        queue.add(post(Importance.ALERT));
        assertEquals(2, queue.takeDropped());
        queue.close();
        assertSame(ban, queue.take());
        assertSame(another, queue.take());
        assertNull(queue.take());
    }
}
