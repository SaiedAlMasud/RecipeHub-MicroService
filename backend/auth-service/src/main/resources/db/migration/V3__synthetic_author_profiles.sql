-- Synthetic, disabled profile-only authors used by recipe-service's synthetic
-- seed recipes for the MVP home/browse experience. They cannot authenticate.
INSERT INTO users (id, email, password_hash, display_name, avatar_url, enabled, created_at, updated_at)
VALUES
    ('a0000000-0000-4000-8000-000000000001', 'nusrat.seed@recipehub.invalid',
     '!disabled-synthetic-profile!', 'Nusrat J.', NULL, false, now(), now()),
    ('a0000000-0000-4000-8000-000000000002', 'tanvir.seed@recipehub.invalid',
     '!disabled-synthetic-profile!', 'Tanvir A.', NULL, false, now(), now()),
    ('a0000000-0000-4000-8000-000000000003', 'maya.seed@recipehub.invalid',
     '!disabled-synthetic-profile!', 'Maya R.', NULL, false, now(), now()),
    ('a0000000-0000-4000-8000-000000000004', 'arif.seed@recipehub.invalid',
     '!disabled-synthetic-profile!', 'Chef Arif', NULL, false, now(), now())
ON CONFLICT (id) DO NOTHING;
