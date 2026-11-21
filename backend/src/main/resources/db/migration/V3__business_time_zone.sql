-- Working hours are stored as local times, so the system needs to know in which time zone to read them.
INSERT INTO system_setting (key, value, description)
VALUES ('business.time_zone', 'Europe/Vilnius', 'Time zone in which working hours and calendar days are interpreted')
ON CONFLICT (key) DO NOTHING;
