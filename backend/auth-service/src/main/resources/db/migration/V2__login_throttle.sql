CREATE TABLE login_throttle_buckets (
    bucket_type varchar(20) NOT NULL,
    key_hash varchar(64) NOT NULL,
    window_started_at timestamptz NOT NULL,
    failure_count integer NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_login_throttle_buckets PRIMARY KEY (bucket_type, key_hash),
    CONSTRAINT ck_login_throttle_buckets_type CHECK (
        bucket_type IN ('EMAIL_IP', 'EMAIL', 'IP')
    ),
    CONSTRAINT ck_login_throttle_buckets_key_hash CHECK (
        key_hash ~ '^[0-9a-f]{64}$'
    ),
    CONSTRAINT ck_login_throttle_buckets_failure_count CHECK (
        failure_count >= 1
    )
);

CREATE INDEX idx_login_throttle_buckets_window_started_at
    ON login_throttle_buckets (window_started_at);
