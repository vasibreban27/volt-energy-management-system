-- Usernames and emails must be unique regardless of letter case.
-- Emails are also stored in lower case so case-insensitive lookups find at most one row.
UPDATE users SET email = lower(btrim(email)) WHERE email <> lower(btrim(email));

ALTER TABLE users DROP CONSTRAINT uk_users_email;
CREATE UNIQUE INDEX uk_users_email_lower ON users (lower(email));
CREATE UNIQUE INDEX uk_users_username_lower ON users (lower(username));
