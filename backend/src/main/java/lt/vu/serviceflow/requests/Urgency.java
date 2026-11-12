package lt.vu.serviceflow.requests;

/** How urgent the customer says the request is. It raises the priority weight and shortens the SLA. */
public enum Urgency {
    NORMAL(1, 1.0),
    URGENT(3, 0.5),
    EMERGENCY(9, 0.25);

    private final int weightFactor;
    private final double slaFactor;

    Urgency(int weightFactor, double slaFactor) {
        this.weightFactor = weightFactor;
        this.slaFactor = slaFactor;
    }

    public int weightFactor() { return weightFactor; }

    public double slaFactor() { return slaFactor; }
}
