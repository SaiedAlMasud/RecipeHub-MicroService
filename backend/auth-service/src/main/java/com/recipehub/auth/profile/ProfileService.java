package com.recipehub.auth.profile;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.recipehub.auth.exception.ValidationFailedException;
import com.recipehub.auth.registration.AvatarUrlPolicy;
import com.recipehub.auth.registration.PasswordPolicy;
import com.recipehub.auth.registration.UserProfileResponse;
import com.recipehub.auth.token.RefreshTokenFamily;
import com.recipehub.auth.token.RefreshTokenFamilyRepository;
import com.recipehub.auth.user.Role;
import com.recipehub.auth.user.User;
import com.recipehub.auth.user.UserRepository;
import com.recipehub.auth.user.UserRole;
import com.recipehub.auth.user.UserRoleRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RefreshTokenFamilyRepository familyRepository;
    private final PasswordEncoder passwordEncoder;

    public ProfileService(
            UserRepository userRepository,
            UserRoleRepository userRoleRepository,
            RefreshTokenFamilyRepository familyRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.familyRepository = familyRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        User user = requireUser(userId);
        return toProfile(user);
    }

    @Transactional
    public UserProfileResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(request, "request");
        if (!request.isDisplayNamePresent() && !request.isAvatarUrlPresent()) {
            throw new ValidationFailedException(
                    "request", "at least one of displayName or avatarUrl is required");
        }
        if (request.isDisplayNamePresent()) {
            String displayName = request.getDisplayName();
            if (displayName == null || displayName.length() < 2 || displayName.length() > 100) {
                throw new ValidationFailedException(
                        "displayName", "must be between 2 and 100 characters");
            }
        }
        if (request.isAvatarUrlPresent()
                && request.getAvatarUrl() != null
                && !AvatarUrlPolicy.isValid(request.getAvatarUrl())) {
            throw new ValidationFailedException(
                    "avatarUrl", "must be an absolute http or https URL up to 2048 characters");
        }

        User user = requireUser(userId);
        String displayName = request.isDisplayNamePresent()
                ? request.getDisplayName()
                : user.getDisplayName();
        String avatarUrl = request.isAvatarUrlPresent()
                ? request.getAvatarUrl()
                : user.getAvatarUrl();
        user.updateProfile(displayName, avatarUrl, Instant.now());
        userRepository.saveAndFlush(user);
        return toProfile(user);
    }

    @Transactional
    public void changePassword(UUID userId, PasswordChangeRequest request) {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(request, "request");
        User user = requireUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ValidationFailedException("currentPassword", "is incorrect");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new ValidationFailedException(
                    "newPassword", "must be different from current password");
        }
        if (!PasswordPolicy.isValid(request.newPassword())) {
            throw new ValidationFailedException(
                    "newPassword", "must be between 8 and 72 UTF-8 bytes");
        }

        Instant now = Instant.now();
        user.updatePasswordHash(passwordEncoder.encode(request.newPassword()), now);
        userRepository.saveAndFlush(user);
        List<RefreshTokenFamily> families = familyRepository.findByUserIdForUpdate(userId);
        for (RefreshTokenFamily family : families) {
            family.revoke(now);
        }
        familyRepository.saveAllAndFlush(families);
    }

    private User requireUser(UUID userId) {
        return userRepository.findById(userId)
                .filter(User::isEnabled)
                .orElseThrow(InvalidTokenSubjectException::new);
    }

    private UserProfileResponse toProfile(User user) {
        List<String> roles = userRoleRepository.findByUser_Id(user.getId()).stream()
                .map(UserRole::getId)
                .map(userRoleId -> userRoleId.getRole())
                .sorted()
                .map(Role::name)
                .toList();
        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getAvatarUrl(),
                roles,
                user.getCreatedAt());
    }
}
