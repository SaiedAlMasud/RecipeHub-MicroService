package com.recipehub.auth.throttle;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoginThrottleService {

    static final Duration WINDOW = Duration.ofMinutes(15);
    static final int EMAIL_IP_LIMIT = 5;
    static final int EMAIL_LIMIT = 30;
    static final int IP_LIMIT = 20;

    private final LoginThrottleHasher hasher;
    private final LoginThrottleBucketRepository repository;

    public LoginThrottleService(
            LoginThrottleHasher hasher,
            LoginThrottleBucketRepository repository) {
        this.hasher = hasher;
        this.repository = repository;
    }

    public LoginThrottleKeys keysFor(String normalizedEmail, String clientIp) {
        Objects.requireNonNull(normalizedEmail, "normalizedEmail");
        Objects.requireNonNull(clientIp, "clientIp");
        return hasher.keysFor(normalizedEmail, clientIp);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void checkBlocked(LoginThrottleKeys keys) {
        Objects.requireNonNull(keys, "keys");
        acquireLocks(keys);
        Instant now = Instant.now();
        List<LoginThrottleBucket> buckets = repository.findAllByIdIn(List.of(
                id(LoginThrottleBucketType.EMAIL_IP, keys.emailIpHash()),
                id(LoginThrottleBucketType.EMAIL, keys.emailHash()),
                id(LoginThrottleBucketType.IP, keys.ipHash())));
        Instant windowCutoff = now.minus(WINDOW);
        long retryAfterSeconds = 0;
        for (LoginThrottleBucket bucket : buckets) {
            if (!bucket.getWindowStartedAt().isAfter(windowCutoff)
                    || bucket.getFailureCount() < limitFor(bucket.getId().getBucketType())) {
                continue;
            }
            Instant retryAt = bucket.getWindowStartedAt().plus(WINDOW);
            retryAfterSeconds = Math.max(retryAfterSeconds, retryAfterSeconds(now, retryAt));
        }
        if (retryAfterSeconds > 0) {
            throw new RateLimitedException(retryAfterSeconds);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordFailure(LoginThrottleKeys keys, Instant now) {
        Objects.requireNonNull(keys, "keys");
        Objects.requireNonNull(now, "now");
        Instant windowCutoff = now.minus(WINDOW);
        repository.deleteExpired(windowCutoff);
        repository.recordFailure(
                keys.emailIpHash(),
                keys.emailHash(),
                keys.ipHash(),
                now,
                windowCutoff);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void resetAfterSuccess(LoginThrottleKeys keys, Instant now) {
        Objects.requireNonNull(keys, "keys");
        Objects.requireNonNull(now, "now");
        repository.deleteExpired(now.minus(WINDOW));
        repository.resetAfterSuccess(keys.emailIpHash(), keys.emailHash());
    }

    private void acquireLocks(LoginThrottleKeys keys) {
        repository.acquireTransactionLock(
                LoginThrottleBucketType.EMAIL_IP.name() + ":" + keys.emailIpHash());
        repository.acquireTransactionLock(
                LoginThrottleBucketType.EMAIL.name() + ":" + keys.emailHash());
        repository.acquireTransactionLock(
                LoginThrottleBucketType.IP.name() + ":" + keys.ipHash());
    }

    private static LoginThrottleBucketId id(
            LoginThrottleBucketType type,
            String keyHash) {
        return new LoginThrottleBucketId(type, keyHash);
    }

    private static int limitFor(LoginThrottleBucketType type) {
        return switch (type) {
            case EMAIL_IP -> EMAIL_IP_LIMIT;
            case EMAIL -> EMAIL_LIMIT;
            case IP -> IP_LIMIT;
        };
    }

    private static long retryAfterSeconds(Instant now, Instant retryAt) {
        Duration remaining = Duration.between(now, retryAt);
        if (remaining.isNegative() || remaining.isZero()) {
            return 1;
        }
        long seconds = remaining.toSeconds();
        if (remaining.minusSeconds(seconds).isPositive()) {
            seconds++;
        }
        return Math.max(1, seconds);
    }
}
