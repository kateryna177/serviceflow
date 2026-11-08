package lt.vu.serviceflow.users;

public record UserDto(Long id, String email, String fullName, String phone, Role role, boolean enabled) {

    public static UserDto from(AppUser u) {
        return new UserDto(u.getId(), u.getEmail(), u.getFullName(), u.getPhone(), u.getRole(), u.isEnabled());
    }
}
