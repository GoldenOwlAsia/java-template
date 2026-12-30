-- The app matches emails case-insensitively (findByEmailIgnoreCase), so uniqueness must too:
-- otherwise Bob@x.com and bob@x.com can both exist and OAuth2 linking picks either.
-- Fails if such duplicates already exist; resolve them before deploying.
DROP INDEX IF EXISTS uq_go_user_email_active;

CREATE UNIQUE INDEX IF NOT EXISTS uq_go_user_email_lower_active
    ON GO_USER (LOWER(email))
    WHERE deleted IS NOT TRUE;
