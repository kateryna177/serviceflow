package lt.vu.serviceflow.requests;

/** Who is making the call: the user id and whether the user is staff (dispatcher or administrator). */
public record Actor(Long userId, boolean staff) {
}
