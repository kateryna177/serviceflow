package lt.vu.serviceflow.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lt.vu.serviceflow.notifications.NotificationTexts.Cause;
import lt.vu.serviceflow.notifications.NotificationTexts.Text;
import lt.vu.serviceflow.notifications.NotificationTexts.VisitInfo;
import org.junit.jupiter.api.Test;

class NotificationTextsTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");

    private static Instant at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 11, day, hour, minute).atZone(ZONE).toInstant();
    }

    private static VisitInfo visit() {
        return new VisitInfo(10L, "Boiler repair", "Tilzes 1", "Siauliai", "Jane Customer", "Tom Technician",
                at(24, 8, 5), at(24, 9, 5));
    }

    @Test
    void timesAreShownInTheBusinessTimeZone() {
        // 06:05 UTC is 08:05 in Vilnius in winter
        assertThat(NotificationTexts.when(at(24, 8, 5), at(24, 9, 5), ZONE)).isEqualTo("Tue 24 Nov, 08:05–09:05");
    }

    @Test
    void theCustomerIsToldWhenAndWithWhom() {
        Text text = NotificationTexts.customerScheduled(visit(), ZONE);

        assertThat(text.subject()).isEqualTo("Visit scheduled: Boiler repair (request #10)");
        assertThat(text.body()).contains("Tue 24 Nov, 08:05–09:05", "Tom Technician", "Tilzes 1, Siauliai");
    }

    @Test
    void aMovedVisitShowsTheOldAndTheNewTime() {
        Text text = NotificationTexts.customerRescheduled(visit(), at(23, 10, 0), at(23, 11, 0), ZONE);

        assertThat(text.subject()).contains("Visit moved");
        assertThat(text.body()).contains("Tue 24 Nov, 08:05", "before: Mon 23 Nov, 10:00");
    }

    @Test
    void aCancelledRequestAndALostVisitAreWordedDifferently() {
        Text cancelled = NotificationTexts.customerCancelled(visit(), Cause.REQUEST_CANCELLED, ZONE);
        Text lost = NotificationTexts.customerCancelled(visit(), Cause.TECHNICIAN_ABSENT, ZONE);

        assertThat(cancelled.subject()).contains("Request cancelled");
        assertThat(cancelled.body()).doesNotContain("new time");
        assertThat(lost.subject()).contains("Visit cancelled");
        assertThat(lost.body()).contains("technician is absent", "you will get a new time");
    }

    @Test
    void theTechnicianGetsTheAddressAndTheCustomerName() {
        Text fresh = NotificationTexts.technicianScheduled(visit(), ZONE);
        Text changed = NotificationTexts.technicianRescheduled(visit(), at(23, 10, 0), at(23, 11, 0), ZONE);
        Text taken = NotificationTexts.technicianVisitTaken(visit(), ZONE);

        assertThat(fresh.subject()).startsWith("New visit");
        assertThat(fresh.body()).contains("Tilzes 1, Siauliai", "Jane Customer");
        assertThat(changed.body()).contains("before: Mon 23 Nov, 10:00");
        assertThat(taken.body()).contains("another technician", "You do not need to go");
    }

    @Test
    void everySubjectFitsTheColumn() {
        VisitInfo longName = new VisitInfo(123456L, "A".repeat(80), "Street", "City", "Customer", "Technician",
                at(24, 8, 0), at(24, 9, 0));

        for (Text t : new Text[] {NotificationTexts.customerScheduled(longName, ZONE),
                NotificationTexts.customerRescheduled(longName, at(23, 8, 0), at(23, 9, 0), ZONE),
                NotificationTexts.customerCancelled(longName, Cause.NO_SLOT, ZONE),
                NotificationTexts.technicianScheduled(longName, ZONE),
                NotificationTexts.technicianCancelled(longName, Cause.UNASSIGNED, ZONE)}) {
            assertThat(t.subject().length()).isLessThanOrEqualTo(200);   // VARCHAR(200) in the database
        }
    }
}
