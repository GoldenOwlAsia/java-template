-- Dev-only (spring.flyway.locations in application-dev.yml): re-enable the V2 seed
-- admin / admin123 that V9 disables everywhere else.
UPDATE GO_USER
SET deleted = FALSE
WHERE id = 'user-admin-uuid'
  AND password = '$2a$10$l/.ntO5ngnwgnStHoW/tx.W8b5gMuON7Z54PKAWvS0UpjbUJ9AGqW'
  AND NOT EXISTS (
      SELECT 1 FROM GO_USER u
      WHERE u.id <> 'user-admin-uuid'
        AND u.deleted IS NOT TRUE
        AND (u.username = 'admin' OR u.email = 'admin@example.com')
  );
