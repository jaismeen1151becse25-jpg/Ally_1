package ally;

import java.util.LinkedList;

public class ActivityQueue {

    private LinkedList<String> items = new LinkedList<>();
    private int capacity = 20;

    public synchronized void put(String message) throws InterruptedException {
        while (items.size() == capacity) {
            wait();
        }
        items.add(message);
        notifyAll();
    }

    public synchronized String take() throws InterruptedException {
        while (items.isEmpty()) {
            wait();
        }
        String message = items.removeFirst();
        notifyAll();
        return message;
    }
}
