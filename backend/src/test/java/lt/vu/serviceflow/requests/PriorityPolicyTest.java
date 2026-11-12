package lt.vu.serviceflow.requests;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PriorityPolicyTest {

    private static final Instant CREATED = Instant.parse("2026-11-10T08:00:00Z");

    @Test
    void weightIsBasePriorityTimesUrgencyFactor() {
        assertThat(PriorityPolicy.weight(4, Urgency.NORMAL)).isEqualTo(4);
        assertThat(PriorityPolicy.weight(4, Urgency.URGENT)).isEqualTo(12);
        assertThat(PriorityPolicy.weight(4, Urgency.EMERGENCY)).isEqualTo(36);
        assertThat(PriorityPolicy.weight(1, Urgency.EMERGENCY)).isEqualTo(9);
    }

    @Test
    void emergencyOfALowPriorityServiceStillOutranksANormalHighPriorityOne() {
        assertThat(PriorityPolicy.weight(1, Urgency.EMERGENCY))
                .isGreaterThan(PriorityPolicy.weight(5, Urgency.NORMAL));
    }

    @Test
    void slaDeadlineIsShortenedForUrgentRequests() {
        assertThat(PriorityPolicy.slaDeadline(CREATED, 24, Urgency.NORMAL)).isEqualTo(CREATED.plus(Duration.ofHours(24)));
        assertThat(PriorityPolicy.slaDeadline(CREATED, 24, Urgency.URGENT)).isEqualTo(CREATED.plus(Duration.ofHours(12)));
        assertThat(PriorityPolicy.slaDeadline(CREATED, 24, Urgency.EMERGENCY)).isEqualTo(CREATED.plus(Duration.ofHours(6)));
    }

    @Test
    void slaDeadlineHandlesFractionsOfAnHour() {
        // 72 h * 0.25 = 18 h; 1 h * 0.25 = 15 min
        assertThat(PriorityPolicy.slaDeadline(CREATED, 72, Urgency.EMERGENCY)).isEqualTo(CREATED.plus(Duration.ofHours(18)));
        assertThat(PriorityPolicy.slaDeadline(CREATED, 1, Urgency.EMERGENCY)).isEqualTo(CREATED.plus(Duration.ofMinutes(15)));
    }
}
