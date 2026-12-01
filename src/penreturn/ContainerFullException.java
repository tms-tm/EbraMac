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
