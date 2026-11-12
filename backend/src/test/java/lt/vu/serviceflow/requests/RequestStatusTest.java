package lt.vu.serviceflow.requests;

import static lt.vu.serviceflow.requests.RequestStatus.CANCELLED;
import static lt.vu.serviceflow.requests.RequestStatus.COMPLETED;
import static lt.vu.serviceflow.requests.RequestStatus.IN_PROGRESS;
import static lt.vu.serviceflow.requests.RequestStatus.NEW;
import static lt.vu.serviceflow.requests.RequestStatus.SCHEDULED;
import static lt.vu.serviceflow.requests.RequestStatus.UNSCHEDULED;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RequestStatusTest {

    @Test
    void newRequestCanBeScheduledLeftUnscheduledOrCancelled() {
        assertThat(NEW.allowedNext()).containsExactlyInAnyOrder(SCHEDULED, UNSCHEDULED, CANCELLED);
    }

    @Test
    void workInProgressCanOnlyBeCompleted() {
        assertThat(IN_PROGRESS.allowedNext()).containsExactly(COMPLETED);
        assertThat(IN_PROGRESS.canMoveTo(CANCELLED)).isFalse();
    }

    @Test
    void finishedRequestsCannotChangeAnymore() {
        assertThat(COMPLETED.allowedNext()).isEmpty();
        assertThat(CANCELLED.allowedNext()).isEmpty();
    }

    @Test
    void scheduledRequestCanFallBackToUnscheduledWhenTheScheduleChanges() {
        assertThat(SCHEDULED.canMoveTo(UNSCHEDULED)).isTrue();
        assertThat(SCHEDULED.canMoveTo(COMPLETED)).isFalse();
    }

    @Test
    void noStatusCanSkipAhead() {
        assertThat(NEW.canMoveTo(IN_PROGRESS)).isFalse();
        assertThat(NEW.canMoveTo(COMPLETED)).isFalse();
        assertThat(UNSCHEDULED.canMoveTo(IN_PROGRESS)).isFalse();
    }
}
