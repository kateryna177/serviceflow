package lt.vu.serviceflow.scheduling;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Strategy;

/** Options of one planning run; both fields are optional (14 days and the priority/SLA strategy by default). */
public record PlanCommand(@Min(1) @Max(60) Integer horizonDays, Strategy strategy) {

    public int horizonOrDefault() {
        return horizonDays == null ? 14 : horizonDays;
    }

    public Strategy strategyOrDefault() {
        return strategy == null ? Strategy.PRIORITY_SLA : strategy;
    }
}
