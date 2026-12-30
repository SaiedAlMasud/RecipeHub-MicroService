package com.recipehub.auth.throttle;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "login_throttle_buckets")
public class LoginThrottleBucket {

    @EmbeddedId
    private LoginThrottleBucketId id;

    @Column(name = "window_started_at", nullable = false)
    private Instant windowStartedAt;

    @Column(name = "failure_count", nullable = false)
    private int failureCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LoginThrottleBucket() {
    }

    public LoginThrottleBucketId getId() {
        return id;
    }

    public Instant getWindowStartedAt() {
        return windowStartedAt;
    }

    public int getFailureCount() {
        return failureCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
