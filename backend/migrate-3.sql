ALTER TABLE walls ADD COLUMN credit TEXT NOT NULL DEFAULT '';
ALTER TABLE walls ADD COLUMN licence TEXT NOT NULL DEFAULT 'own';
ALTER TABLE walls ADD COLUMN has_full INTEGER NOT NULL DEFAULT 1;
UPDATE walls SET category = 'mahadev' WHERE category = 'shiva';
UPDATE walls SET category = 'temples' WHERE category = 'temple';
UPDATE walls SET category = 'mantra' WHERE category = 'quotes';
UPDATE walls SET licence = 'uploader', credit = by_name WHERE by_device != '';
