-- Nullable column: existing links never expire. Additive and backward compatible.
ALTER TABLE links ADD COLUMN expires_at TIMESTAMP WITH TIME ZONE;
