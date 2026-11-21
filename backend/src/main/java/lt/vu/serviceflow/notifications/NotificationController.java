package lt.vu.serviceflow.notifications;

import java.util.List;
import lt.vu.serviceflow.requests.Actor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Every signed-in user reads their own notifications. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    /** Number of unread messages, for the counter in the page header. */
    public record UnreadCount(long count) {
    }

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public List<NotificationDto> mine(Authentication auth) {
        return notifications.mine(Actor.from(auth).userId());
    }

    @GetMapping("/unread-count")
    public UnreadCount unread(Authentication auth) {
        return new UnreadCount(notifications.unreadCount(Actor.from(auth).userId()));
    }

    @PostMapping("/{id}/read")
    public NotificationDto read(Authentication auth, @PathVariable Long id) {
        return notifications.markRead(Actor.from(auth).userId(), id);
    }

    @PostMapping("/read-all")
    public UnreadCount readAll(Authentication auth) {
        notifications.markAllRead(Actor.from(auth).userId());
        return new UnreadCount(0);
    }
}
