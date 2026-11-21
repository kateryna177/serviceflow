package lt.vu.serviceflow.scheduling;

import java.time.ZoneId;
import lt.vu.serviceflow.scheduling.core.TravelModel;

/** The parameters of the planning model that the administrator can change (stored in system_setting). */
public record PlanningSettings(TravelModel travel, ZoneId zone) {
}
