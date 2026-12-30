package com.recipehub.auth.throttle;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoginThrottleBucketRepository
        extends JpaRepository<LoginThrottleBucket, LoginThrottleBucketId> {

    @Query("select b from LoginThrottleBucket b where b.id in :ids")
    List<LoginThrottleBucket> findAllByIdIn(
            @Param("ids") Collection<LoginThrottleBucketId> ids);

    @Query(value = """
            SELECT 1
            FROM pg_advisory_xact_lock(hashtextextended(:key, 0))
            """, nativeQuery = true)
    Integer acquireTransactionLock(@Param("key") String key);

    @Modifying
    @Query(value = """
            INSERT INTO login_throttle_buckets
                (bucket_type, key_hash, window_started_at, failure_count, created_at, updated_at)
            VALUES
                ('EMAIL_IP', :emailIpHash, :now, 1, :now, :now),
                ('EMAIL', :emailHash, :now, 1, :now, :now),
                ('IP', :ipHash, :now, 1, :now, :now)
            ON CONFLICT (bucket_type, key_hash) DO UPDATE SET
                failure_count = CASE
                    WHEN login_throttle_buckets.window_started_at <= :windowCutoff THEN 1
                    ELSE login_throttle_buckets.failure_count + 1
                END,
                window_started_at = CASE
                    WHEN login_throttle_buckets.window_started_at <= :windowCutoff THEN :now
                    ELSE login_throttle_buckets.window_started_at
                END,
                updated_at = :now
            """, nativeQuery = true)
    int recordFailure(
            @Param("emailIpHash") String emailIpHash,
            @Param("emailHash") String emailHash,
            @Param("ipHash") String ipHash,
            @Param("now") Instant now,
            @Param("windowCutoff") Instant windowCutoff);

    @Modifying
    @Query(value = """
            DELETE FROM login_throttle_buckets
            WHERE (bucket_type = 'EMAIL_IP' AND key_hash = :emailIpHash)
               OR (bucket_type = 'EMAIL' AND key_hash = :emailHash)
            """, nativeQuery = true)
    int resetAfterSuccess(
            @Param("emailIpHash") String emailIpHash,
            @Param("emailHash") String emailHash);

    @Modifying
    @Query(value = """
            DELETE FROM login_throttle_buckets
            WHERE window_started_at <= :cutoff
            """, nativeQuery = true)
    int deleteExpired(@Param("cutoff") Instant cutoff);
}
