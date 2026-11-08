package lt.vu.serviceflow.auth;

import lt.vu.serviceflow.users.UserDto;

public record AuthResponse(String token, UserDto user) {
}
