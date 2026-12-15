package ally;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

class ActivityQueueTest {

    @Test
    @Timeout(10)
    void everyMessageFromManyProducersIsTakenExactlyOnce() throws Exception {
        ActivityQueue queue = new ActivityQueue();
        int producers = 4;
        int perProducer = 200;

        List<Thread> threads = new ArrayList<>();
        for (int p = 0; p < producers; p++) {
            final int id = p;
            Thread t = new Thread(() -> {
                try {
                    for (int i = 0; i < perProducer; i++) {
                        queue.put(id + "-" + i);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            threads.add(t);
            t.start();
        }

        List<String> received = Collections.synchronizedList(new ArrayList<>());
        Thread consumer = new Thread(() -> {
            try {
                for (int i = 0; i < producers * perProducer; i++) {
                    received.add(queue.take());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        consumer.start();

        for (Thread t : threads) t.join();
        consumer.join();

        assertEquals(producers * perProducer, received.size());
        assertEquals(received.size(), new HashSet<>(received).size());
    }

    @Test
    @Timeout(10)
    void takeWaitsUntilSomethingIsPut() throws Exception {
        ActivityQueue queue = new ActivityQueue();
        List<String> got = new ArrayList<>();
        Thread consumer = new Thread(() -> {
            try {
                got.add(queue.take());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        consumer.start();
        Thread.sleep(200);
        assertTrue(got.isEmpty());

        queue.put("hello");
        consumer.join();
        assertEquals(List.of("hello"), got);
    }
}
