-- Store only SHA-256 (hex) of the mailed verification token: a DB read or backup leak can no longer
-- activate pending accounts. Existing tokens are hashed in place, so links already sent still work
-- (the app hashes the incoming token the same way: SecureTokenUtils.sha256Hex).
ALTER TABLE GO_USER RENAME COLUMN current_verification_token TO verification_token_hash;

UPDATE GO_USER
SET verification_token_hash = encode(sha256(convert_to(verification_token_hash, 'UTF8')), 'hex')
WHERE verification_token_hash IS NOT NULL;

-- Verification looks users up by this hash; only pending users carry one.
CREATE UNIQUE INDEX IF NOT EXISTS uq_go_user_verification_token_hash
    ON GO_USER (verification_token_hash)
    WHERE verification_token_hash IS NOT NULL;
