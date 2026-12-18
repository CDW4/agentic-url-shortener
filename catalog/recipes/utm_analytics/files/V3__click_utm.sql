-- Campaign attribution captured from utm_* query parameters on the short link.
ALTER TABLE clicks ADD COLUMN utm_source VARCHAR(100);
ALTER TABLE clicks ADD COLUMN utm_medium VARCHAR(100);
ALTER TABLE clicks ADD COLUMN utm_campaign VARCHAR(100);
