package com.recipehub.auth.throttle;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public class LoginThrottleBucketId implements Serializable {

    @Enumerated(EnumType.STRING)
    @Column(name = "bucket_type", nullable = false, length = 20)
    private LoginThrottleBucketType bucketType;

    @Column(name = "key_hash", nullable = false, length = 64)
    private String keyHash;

    protected LoginThrottleBucketId() {
    }

    public LoginThrottleBucketId(LoginThrottleBucketType bucketType, String keyHash) {
        this.bucketType = Objects.requireNonNull(bucketType, "bucketType");
        this.keyHash = Objects.requireNonNull(keyHash, "keyHash");
    }

    public LoginThrottleBucketType getBucketType() {
        return bucketType;
    }

    public String getKeyHash() {
        return keyHash;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof LoginThrottleBucketId that)) {
            return false;
        }
        return bucketType == that.bucketType && Objects.equals(keyHash, that.keyHash);
    }

    @Override
    public int hashCode() {
        return Objects.hash(bucketType, keyHash);
    }
}
