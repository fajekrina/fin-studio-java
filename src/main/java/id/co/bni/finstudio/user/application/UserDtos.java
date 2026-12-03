package id.co.bni.finstudio.user.application;

import static id.co.bni.finstudio.common.error.ValidationMessages.NON_EMPTY;

import id.co.bni.finstudio.user.domain.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

/** Setara {@code domains/users/dto.py}. */
public final class UserDtos {

    private UserDtos() {}

    public record UserRegisterRequest(@NotNull @Size(min = 1, message = NON_EMPTY) @Email String email, @NotNull @Size(min = 1, message = NON_EMPTY) String name,
            @NotNull @Size(min = 1, message = NON_EMPTY) String password) {}

    public record UserUpdateRequest(@Size(min = 1, message = NON_EMPTY) String name, @Size(min = 1, message = NON_EMPTY) String password) {}

    /** Tanpa password. */
    public record UserProfile(String userId, String email, String name, boolean isActive, LocalDateTime createdAt,
            LocalDateTime updatedAt) {

        public static UserProfile from(User user) {
            return new UserProfile(user.getUserId(), user.getEmail(), user.getName(), user.isActive(),
                    user.getCreatedAt(), user.getUpdatedAt());
        }
    }
}
