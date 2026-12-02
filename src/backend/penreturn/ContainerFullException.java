package penreturn;

/**
 * Thrown when an item cannot be deposited into a container because it has reached its maximum capacity.
 */
public class ContainerFullException extends Exception {
    private final String containerId;
    private final int capacity;
    private final int currentCount;

    public ContainerFullException(String containerId, int capacity, int currentCount) {
        super("Container " + containerId + " is full (" + currentCount + "/" + capacity + ").");
        this.containerId = containerId;
        this.capacity = capacity;
        this.currentCount = currentCount;
    }

    /** A plain-array store (returns, pickups ...) that has reached its fixed maximum. */
    public ContainerFullException(String store, int max) {
        super("The " + store + " list is full (maximum " + max + ").");
        this.containerId = store;
        this.capacity = max;
        this.currentCount = max;
    }

    public String getContainerId() {
        return containerId;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getCurrentCount() {
        return currentCount;
    }
}
