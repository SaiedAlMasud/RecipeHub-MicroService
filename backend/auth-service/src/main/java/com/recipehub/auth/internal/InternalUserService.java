package com.recipehub.auth.internal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.recipehub.auth.exception.ValidationFailedException;
import com.recipehub.auth.user.User;
import com.recipehub.auth.user.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InternalUserService {

    private static final int MAX_IDS = 100;

    private final UserRepository userRepository;

    public InternalUserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public InternalUsersResponse findSummaries(String rawIds) {
        if (rawIds == null || rawIds.isBlank()) {
            throw new ValidationFailedException("ids", "must contain 1 to 100 comma-separated UUIDs");
        }
        String[] parts = rawIds.split(",", -1);
        if (parts.length < 1 || parts.length > MAX_IDS) {
            throw new ValidationFailedException("ids", "must contain 1 to 100 comma-separated UUIDs");
        }
        Set<UUID> requested = new LinkedHashSet<>();
        for (String part : parts) {
            String candidate = part.trim();
            if (candidate.isEmpty()) {
                throw new ValidationFailedException("ids", "contains an invalid UUID");
            }
            try {
                requested.add(UUID.fromString(candidate));
            } catch (IllegalArgumentException exception) {
                throw new ValidationFailedException("ids", "contains an invalid UUID");
            }
        }
        if (requested.isEmpty()) {
            throw new ValidationFailedException("ids", "must contain 1 to 100 comma-separated UUIDs");
        }

        Map<UUID, User> byId = new HashMap<>();
        for (User user : userRepository.findAllById(requested)) {
            byId.put(user.getId(), user);
        }
        List<InternalUserSummary> users = new ArrayList<>();
        for (UUID id : requested) {
            User user = byId.get(id);
            if (user != null) {
                users.add(new InternalUserSummary(
                        user.getId(), user.getDisplayName(), user.getAvatarUrl()));
            }
        }
        return new InternalUsersResponse(List.copyOf(users));
    }
}
