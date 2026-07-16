-- Performance indexes for auth.users lookup columns
CREATE INDEX idx_users_email    ON auth.users(email);
CREATE INDEX idx_users_username ON auth.users(username);

