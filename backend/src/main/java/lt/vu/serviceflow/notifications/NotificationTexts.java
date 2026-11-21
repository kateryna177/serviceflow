package lt.vu.serviceflow.notifications;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * The wording of the messages, kept apart from the database and the services so that it can be tested alone.
 * Times are shown in the business time zone, because that is the clock the customer and the technician live by.
 */
public final class NotificationTexts {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);

    private NotificationTexts() {
    }

    /** What the message is about: one visit of one request. */
    public record VisitInfo(Long requestId, String serviceName, String address, String city, String customerName,
                            String technicianName, Instant start, Instant end) {
    }

    /** A finished message: a short subject and a body of one or two sentences. */
    public record Text(String subject, String body) {
    }

    /** Why a visit was cancelled. */
    public enum Cause {
        REQUEST_CANCELLED("the request was cancelled"),
        UNASSIGNED("the dispatcher took the visit back"),
        TECHNICIAN_ABSENT("the technician is absent at that time"),
        NO_SLOT("no other free time was found yet");

        private final String sentence;

        Cause(String sentence) {
            this.sentence = sentence;
        }

        String sentence() {
            return sentence;
        }
    }

    /** "Tue 24 Nov, 08:05-09:05" in the business time zone. */
    public static String when(Instant start, Instant end, ZoneId zone) {
        return DAY.format(start.atZone(zone)) + ", " + TIME.format(start.atZone(zone)) + "–"
                + TIME.format(end.atZone(zone));
    }

    private static String what(VisitInfo v) {
        return v.serviceName() + " (request #" + v.requestId() + ")";
    }

    private static String where(VisitInfo v) {
        return v.address() + ", " + v.city();
    }

    // ------------------------------------------------------------------ for the customer

    public static Text customerScheduled(VisitInfo v, ZoneId zone) {
        return new Text("Visit scheduled: " + what(v),
                "A technician will visit you on " + when(v.start(), v.end(), zone) + ". Technician: "
                        + v.technicianName() + ". Address: " + where(v) + ".");
    }

    public static Text customerRescheduled(VisitInfo v, Instant oldStart, Instant oldEnd, ZoneId zone) {
        return new Text("Visit moved: " + what(v),
                "Your visit now takes place on " + when(v.start(), v.end(), zone) + " (before: "
                        + when(oldStart, oldEnd, zone) + "). Technician: " + v.technicianName() + ".");
    }

    public static Text customerCancelled(VisitInfo v, Cause cause, ZoneId zone) {
        if (cause == Cause.REQUEST_CANCELLED) {
            return new Text("Request cancelled: " + what(v),
                    "Your request was cancelled. The visit planned for " + when(v.start(), v.end(), zone)
                            + " will not take place.");
        }
        return new Text("Visit cancelled: " + what(v),
                "The visit planned for " + when(v.start(), v.end(), zone) + " was cancelled because "
                        + cause.sentence() + ". The request stays open and you will get a new time.");
    }

    // ------------------------------------------------------------------ for the technician

    public static Text technicianScheduled(VisitInfo v, ZoneId zone) {
        return new Text("New visit: " + what(v),
                when(v.start(), v.end(), zone) + " at " + where(v) + ". Customer: " + v.customerName() + ".");
    }

    public static Text technicianRescheduled(VisitInfo v, Instant oldStart, Instant oldEnd, ZoneId zone) {
        return new Text("Visit changed: " + what(v),
                "The visit now takes place on " + when(v.start(), v.end(), zone) + " (before: "
                        + when(oldStart, oldEnd, zone) + ") at " + where(v) + ". Customer: " + v.customerName() + ".");
    }

    public static Text technicianCancelled(VisitInfo v, Cause cause, ZoneId zone) {
        return new Text("Visit cancelled: " + what(v),
                "The visit on " + when(v.start(), v.end(), zone) + " at " + where(v) + " is cancelled: "
                        + cause.sentence() + ".");
    }

    /** The visit went to another technician or another time: the old technician is told it is no longer theirs. */
    public static Text technicianVisitTaken(VisitInfo v, ZoneId zone) {
        return new Text("Visit cancelled: " + what(v),
                "The visit on " + when(v.start(), v.end(), zone) + " at " + where(v)
                        + " was given to another technician. You do not need to go.");
    }
}
