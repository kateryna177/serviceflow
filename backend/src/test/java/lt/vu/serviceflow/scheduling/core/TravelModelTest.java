package lt.vu.serviceflow.scheduling.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;

import org.junit.jupiter.api.Test;

class TravelModelTest {

    private static final GeoPoint CENTER = new GeoPoint(55.9349, 23.3137);
    private final TravelModel model = new TravelModel(40, 1.3);

    @Test
    void sameAndNearbyPointsCostNothing() {
        assertThat(model.minutes(CENTER, CENTER)).isZero();
    }

    @Test
    void oneTenthOfADegreeOfLatitudeIsAboutElevenKilometres() {
        GeoPoint north = new GeoPoint(CENTER.latitude() + 0.1, CENTER.longitude());
        assertThat(TravelModel.haversineKm(CENTER, north)).isCloseTo(11.12, offset(0.05));
    }

    @Test
    void minutesApplyRoadFactorAndAverageSpeedAndRoundUp() {
        GeoPoint north = new GeoPoint(CENTER.latitude() + 0.1, CENTER.longitude());
        // 11.12 km x 1.3 = 14.46 km; at 40 km/h that is 21.7 min -> 22 min
        assertThat(model.minutes(CENTER, north)).isEqualTo(22);
    }

    @Test
    void travelTimeIsSymmetric() {
        GeoPoint other = new GeoPoint(55.95, 23.35);
        assertThat(model.minutes(CENTER, other)).isEqualTo(model.minutes(other, CENTER));
    }

    @Test
    void invalidParametersAreRejected() {
        assertThatThrownBy(() -> new TravelModel(0, 1.3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TravelModel(40, 0.5)).isInstanceOf(IllegalArgumentException.class);
    }
}
