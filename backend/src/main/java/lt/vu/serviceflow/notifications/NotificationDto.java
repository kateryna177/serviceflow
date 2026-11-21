package lt.vu.serviceflow.notifications;

import java.time.Instant;

public record NotificationDto(Long id, NotificationType type, Long requestId, String subject, String body,
                              Instant createdAt, Instant readAt) {

    static NotificationDto from(Notification n) {
        return new NotificationDto(n.getId(), n.getType(), n.getRequestId(), n.getSubject(), n.getBody(),
                n.getCreatedAt(), n.getReadAt());
    }
}
