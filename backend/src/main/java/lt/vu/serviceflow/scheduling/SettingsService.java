package lt.vu.serviceflow.scheduling;

import java.time.ZoneId;
import java.util.Map;
import java.util.stream.Collectors;
import lt.vu.serviceflow.scheduling.core.TravelModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService {

    private static final double DEFAULT_SPEED_KMH = 40;
    private static final double DEFAULT_ROAD_FACTOR = 1.3;
    private static final String DEFAULT_ZONE = "Europe/Vilnius";

    private final SystemSettingRepository settings;

    public SettingsService(SystemSettingRepository settings) {
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public PlanningSettings planning() {
        Map<String, String> values = settings.findAll().stream()
                .collect(Collectors.toMap(SystemSetting::getKey, SystemSetting::getValue, (a, b) -> b));
        double speed = number(values, "planning.avg_speed_kmh", DEFAULT_SPEED_KMH);
        double roadFactor = number(values, "planning.road_factor", DEFAULT_ROAD_FACTOR);
        ZoneId zone = ZoneId.of(values.getOrDefault("business.time_zone", DEFAULT_ZONE));
        return new PlanningSettings(new TravelModel(speed, roadFactor), zone);
    }

    private static double number(Map<String, String> values, String key, double fallback) {
        String raw = values.get(key);
        if (raw == null) {
            return fallback;
        }
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
