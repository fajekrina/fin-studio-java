package id.co.bni.finstudio.user.application;

import id.co.bni.finstudio.common.id.UlidGenerator;
import id.co.bni.finstudio.user.application.UserDtos.UserProfile;
import id.co.bni.finstudio.user.application.UserDtos.UserRegisterRequest;
import id.co.bni.finstudio.user.application.UserDtos.UserUpdateRequest;
import id.co.bni.finstudio.user.domain.User;
import id.co.bni.finstudio.user.domain.UserRepository;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Setara {@code domains/users/_service.py}. */
@Service
public class UserService {

    private final UserRepository users;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UserService(UserRepository users) {
        this.users = users;
    }

    @Transactional
    public UserProfile register(UserRegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (users.findByEmail(email).isPresent()) {
            throw new EmailAlreadyRegisteredException();
        }
        User user = new User(UlidGenerator.newId(), email, request.name(), passwordEncoder.encode(request.password()));
        return UserProfile.from(users.saveAndFlush(user));
    }

    @Transactional(readOnly = true)
    public Optional<UserProfile> getProfile(String userId) {
        return users.findById(userId).map(UserProfile::from);
    }

    @Transactional(readOnly = true)
    public Optional<UserProfile> getByEmail(String email) {
        return users.findByEmail(email).map(UserProfile::from);
    }

    @Transactional
    public Optional<UserProfile> updateUser(String userId, UserUpdateRequest request) {
        return users.findById(userId).map(user -> {
            if (request.name() != null) {
                user.setName(request.name());
            }
            if (request.password() != null) {
                user.setPassword(passwordEncoder.encode(request.password()));
            }
            return UserProfile.from(users.saveAndFlush(user));
        });
    }

    /** Hash bcrypt Python ($2b$) bisa diverifikasi oleh BCryptPasswordEncoder. */
    public boolean verifyPassword(String rawPassword, String hash) {
        return passwordEncoder.matches(rawPassword, hash);
    }

    /** pydantic EmailStr menormalkan bagian domain menjadi huruf kecil. */
    static String normalizeEmail(String email) {
        int at = email.lastIndexOf('@');
        if (at < 0) {
            return email;
        }
        return email.substring(0, at) + email.substring(at).toLowerCase(Locale.ROOT);
    }
}
