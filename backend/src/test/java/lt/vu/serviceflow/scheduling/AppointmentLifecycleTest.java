package lt.vu.serviceflow.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import lt.vu.serviceflow.common.ConflictException;
import org.junit.jupiter.api.Test;

class AppointmentLifecycleTest {

    private static final Instant START = Instant.parse("2026-11-23T08:00:00Z");

    private static Appointment visit(AppointmentStatus status) {
        return new Appointment(1L, 7L, START, START.plusSeconds(3600), 0, status, true, "x");
    }

    @Test
    void aConfirmedVisitCanBeStartedAndThenCompleted() {
        Appointment visit = visit(AppointmentStatus.CONFIRMED);

        visit.start();
        assertThat(visit.getStatus()).isEqualTo(AppointmentStatus.IN_PROGRESS);

        visit.complete();
        assertThat(visit.getStatus()).isEqualTo(AppointmentStatus.DONE);
    }

    @Test
    void aProposedVisitCannotBeStarted() {
        assertThatThrownBy(() -> visit(AppointmentStatus.PROPOSED).start()).isInstanceOf(ConflictException.class);
    }

    @Test
    void aVisitThatWasNotStartedCannotBeCompleted() {
        assertThatThrownBy(() -> visit(AppointmentStatus.CONFIRMED).complete()).isInstanceOf(ConflictException.class);
    }

    @Test
    void aVisitInProgressCannotBeCancelled() {
        Appointment visit = visit(AppointmentStatus.CONFIRMED);
        visit.start();

        assertThatThrownBy(visit::cancel).isInstanceOf(ConflictException.class);
    }

    @Test
    void aFinishedVisitCannotBeStartedAgain() {
        Appointment visit = visit(AppointmentStatus.CONFIRMED);
        visit.start();
        visit.complete();

        assertThatThrownBy(visit::start).isInstanceOf(ConflictException.class);
    }
}
