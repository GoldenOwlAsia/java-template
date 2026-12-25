-- V2 seeds admin/admin123 on every environment. Soft-delete that account while it still
-- has the published default password; an admin whose password was rotated is untouched.
-- Profile dev restores it via db/seed/dev/R__dev_admin.sql.
UPDATE GO_USER
SET deleted = TRUE
WHERE id = 'user-admin-uuid'
  AND password = '$2a$10$l/.ntO5ngnwgnStHoW/tx.W8b5gMuON7Z54PKAWvS0UpjbUJ9AGqW';
