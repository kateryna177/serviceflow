package lt.vu.serviceflow.scheduling;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Set;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Strategy;

/**
 * Options of one planning run. Every field is optional: 14 days, the priority/SLA strategy, only open requests
 * (no re-planning) and all of them.
 *
 * @param replanUnlocked also release the visits that an earlier automatic run created (not started, not locked)
 *                       and plan them again together with the open requests; manual visits are never touched
 * @param requestIds     plan only these requests (null or empty means every candidate)
 */
public record PlanCommand(@Min(1) @Max(60) Integer horizonDays, Strategy strategy, Boolean replanUnlocked,
                          Set<Long> requestIds) {

    /** Defaults for everything. */
    public static PlanCommand defaults() {
        return new PlanCommand(null, null, null, null);
    }

    public int horizonOrDefault() {
        return horizonDays == null ? 14 : horizonDays;
    }

    public Strategy strategyOrDefault() {
        return strategy == null ? Strategy.PRIORITY_SLA : strategy;
    }

    public boolean replanUnlockedOrDefault() {
        return replanUnlocked != null && replanUnlocked;
    }

    public boolean selects(Long requestId) {
        return requestIds == null || requestIds.isEmpty() || requestIds.contains(requestId);
    }
}
