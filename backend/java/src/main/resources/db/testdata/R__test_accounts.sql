-- Test accounts for the local and CI environments. The prod profile never loads this folder.
-- test_admin / Admin-Test-2026
INSERT INTO sim_user (public_id, username, email, password_hash, status, email_verified_at, password_updated_at)
VALUES ('01TEST00000000000000000001', 'test_admin', 'admin@simrecrut.test',
    '{pbkdf2-v1}12307002b358ef871ceaf430b7c958cfad3cd57cbedc0768f8f142f8feedf6ac7530ed672712a79a6e247b48785d45df',
    'ACTIVE', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)) ON DUPLICATE KEY UPDATE username = username;
INSERT INTO sim_user_role (user_id, role_id)
SELECT u.id, r.id FROM sim_user u JOIN sim_role r ON r.role_code = 'ADMIN'
WHERE u.username = 'test_admin' AND NOT EXISTS (SELECT 1 FROM sim_user_role x WHERE x.user_id = u.id AND x.role_id = r.id);
-- test_candidate / Candidate-Test-2026
INSERT INTO sim_user (public_id, username, email, password_hash, status, email_verified_at, password_updated_at)
VALUES ('01TEST00000000000000000002', 'test_candidate', 'candidate@simrecrut.test',
    '{pbkdf2-v1}22ce59165540b9342ee143a0bab609444184adbf6279f4a1e95570e31484ac25c28895e0443eb1b995d6df71d39136f8',
    'ACTIVE', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)) ON DUPLICATE KEY UPDATE username = username;
INSERT INTO sim_user_role (user_id, role_id)
SELECT u.id, r.id FROM sim_user u JOIN sim_role r ON r.role_code = 'CANDIDATE'
WHERE u.username = 'test_candidate' AND NOT EXISTS (SELECT 1 FROM sim_user_role x WHERE x.user_id = u.id AND x.role_id = r.id);
