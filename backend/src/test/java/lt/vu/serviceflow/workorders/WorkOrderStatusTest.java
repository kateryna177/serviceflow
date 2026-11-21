package lt.vu.serviceflow.workorders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import lt.vu.serviceflow.common.ConflictException;
import org.junit.jupiter.api.Test;

class WorkOrderStatusTest {

    private static final Instant NOW = Instant.parse("2026-11-23T06:00:00Z");

    @Test
    void theLifeCycleRunsNewAssignedInProgressCompleted() {
        assertThat(WorkOrderStatus.NEW.allowedNext()).containsExactlyInAnyOrder(
                WorkOrderStatus.ASSIGNED, WorkOrderStatus.CANCELLED);
        assertThat(WorkOrderStatus.ASSIGNED.allowedNext()).containsExactlyInAnyOrder(
                WorkOrderStatus.IN_PROGRESS, WorkOrderStatus.CANCELLED);
        assertThat(WorkOrderStatus.IN_PROGRESS.allowedNext()).containsExactly(WorkOrderStatus.COMPLETED);
    }

    @Test
    void finishedOrdersAreFinal() {
        assertThat(WorkOrderStatus.COMPLETED.allowedNext()).isEmpty();
        assertThat(WorkOrderStatus.CANCELLED.allowedNext()).isEmpty();
    }

    @Test
    void aNewOrderIsCreatedNewAndBecomesAssigned() {
        WorkOrder order = new WorkOrder(100L, NOW);
        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.NEW);

        order.assign();

        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.ASSIGNED);
    }

    @Test
    void startAndCompleteRecordTheTimesAndTheSummary() {
        WorkOrder order = new WorkOrder(100L, NOW);
        order.assign();

        order.start(NOW.plusSeconds(60));
        order.complete("Replaced the filter", NOW.plusSeconds(3600));

        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.COMPLETED);
        assertThat(order.getStartedAt()).isEqualTo(NOW.plusSeconds(60));
        assertThat(order.getCompletedAt()).isEqualTo(NOW.plusSeconds(3600));
        assertThat(order.getWorkSummary()).isEqualTo("Replaced the filter");
    }

    @Test
    void anOrderThatWasNotStartedCannotBeCompleted() {
        WorkOrder order = new WorkOrder(100L, NOW);
        order.assign();

        assertThatThrownBy(() -> order.complete("done", NOW)).isInstanceOf(ConflictException.class);
        assertThat(order.getCompletedAt()).isNull();
    }

    @Test
    void aStartedOrderCannotBeCancelled() {
        WorkOrder order = new WorkOrder(100L, NOW);
        order.assign();
        order.start(NOW);

        assertThatThrownBy(order::cancel).isInstanceOf(ConflictException.class);
    }

    @Test
    void anAssignedOrderCanBeCancelledAndThenNothingElseHappens() {
        WorkOrder order = new WorkOrder(100L, NOW);
        order.assign();

        order.cancel();

        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.CANCELLED);
        assertThatThrownBy(() -> order.start(NOW)).isInstanceOf(ConflictException.class);
    }
}
