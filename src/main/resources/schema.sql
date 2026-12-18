CREATE TABLE IF NOT EXISTS households (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  address VARCHAR(200) NOT NULL
);

CREATE TABLE IF NOT EXISTS app_users (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  email VARCHAR(150) UNIQUE NOT NULL,
  password VARCHAR(200) NOT NULL,
  role VARCHAR(20) NOT NULL,
  household_id BIGINT REFERENCES households (id)
);

CREATE TABLE IF NOT EXISTS rooms (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  floor_name VARCHAR(50) NOT NULL,
  household_id BIGINT REFERENCES households (id)
);

CREATE TABLE IF NOT EXISTS smart_devices (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  type VARCHAR(30) NOT NULL,
  vendor VARCHAR(40) NOT NULL,
  room_id BIGINT REFERENCES rooms (id),
  is_on BOOLEAN NOT NULL DEFAULT FALSE,
  is_online BOOLEAN NOT NULL DEFAULT TRUE,
  temperature DOUBLE PRECISION DEFAULT 22,
  power_watts DOUBLE PRECISION DEFAULT 0
);

CREATE TABLE IF NOT EXISTS automation_rules (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  condition_text VARCHAR(200) NOT NULL,
  action_text VARCHAR(200) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS sensor_readings (
  id BIGSERIAL PRIMARY KEY,
  device_id BIGINT REFERENCES smart_devices (id),
  reading_type VARCHAR(40) NOT NULL,
  reading_value DOUBLE PRECISION NOT NULL,
  recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS alerts (
  id BIGSERIAL PRIMARY KEY,
  message VARCHAR(250) NOT NULL,
  severity VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'NEW',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS energy_records (
  id BIGSERIAL PRIMARY KEY,
  policy VARCHAR(20) NOT NULL,
  total_kwh DOUBLE PRECISION NOT NULL,
  saved_kwh DOUBLE PRECISION NOT NULL,
  recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS device_groups (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  room_id BIGINT REFERENCES rooms (id)
);

CREATE TABLE IF NOT EXISTS group_devices (
  group_id BIGINT REFERENCES device_groups (id) ON DELETE CASCADE,
  device_id BIGINT REFERENCES smart_devices (id) ON DELETE CASCADE,
  PRIMARY KEY (group_id, device_id)
);

CREATE TABLE IF NOT EXISTS scenes (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  description VARCHAR(200)
);

CREATE TABLE IF NOT EXISTS scene_devices (
  scene_id BIGINT REFERENCES scenes (id) ON DELETE CASCADE,
  device_id BIGINT REFERENCES smart_devices (id) ON DELETE CASCADE,
  turn_on BOOLEAN NOT NULL,
  PRIMARY KEY (scene_id, device_id)
);

CREATE TABLE IF NOT EXISTS automation_history (
  id BIGSERIAL PRIMARY KEY,
  rule_id BIGINT REFERENCES automation_rules (id) ON DELETE SET NULL,
  rule_name VARCHAR(100),
  result VARCHAR(30),
  details VARCHAR(250),
  executed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS monitoring_subscriptions (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  reading_type VARCHAR(40) NOT NULL,
  threshold DOUBLE PRECISION NOT NULL,
  comparison VARCHAR(5) NOT NULL,
  severity VARCHAR(20) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE
);

ALTER TABLE smart_devices
ADD COLUMN IF NOT EXISTS fault_message VARCHAR(200);

ALTER TABLE alerts
ADD COLUMN IF NOT EXISTS escalated BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS group_groups (
  parent_group_id BIGINT REFERENCES device_groups (id) ON DELETE CASCADE,
  child_group_id BIGINT REFERENCES device_groups (id) ON DELETE CASCADE,
  PRIMARY KEY (parent_group_id, child_group_id)
);

CREATE TABLE IF NOT EXISTS guest_permissions (
  user_id BIGINT REFERENCES app_users(id) ON DELETE CASCADE,
  device_id BIGINT REFERENCES smart_devices(id) ON DELETE CASCADE,
  PRIMARY KEY (user_id, device_id)
);

ALTER TABLE smart_devices ADD COLUMN IF NOT EXISTS brightness INTEGER NOT NULL DEFAULT 100;
ALTER TABLE monitoring_subscriptions ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES app_users(id);
ALTER TABLE monitoring_subscriptions ADD COLUMN IF NOT EXISTS household_id BIGINT REFERENCES households(id);
ALTER TABLE alerts ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES app_users(id);

-- Household ownership and tenant boundaries.
ALTER TABLE households ADD COLUMN IF NOT EXISTS owner_id BIGINT REFERENCES app_users(id);
ALTER TABLE smart_devices ADD COLUMN IF NOT EXISTS household_id BIGINT REFERENCES households(id);
ALTER TABLE device_groups ADD COLUMN IF NOT EXISTS household_id BIGINT REFERENCES households(id);
ALTER TABLE scenes ADD COLUMN IF NOT EXISTS household_id BIGINT REFERENCES households(id);
ALTER TABLE automation_rules ADD COLUMN IF NOT EXISTS household_id BIGINT REFERENCES households(id);
ALTER TABLE automation_history ADD COLUMN IF NOT EXISTS household_id BIGINT REFERENCES households(id);
ALTER TABLE alerts ADD COLUMN IF NOT EXISTS household_id BIGINT REFERENCES households(id);
ALTER TABLE energy_records ADD COLUMN IF NOT EXISTS household_id BIGINT REFERENCES households(id);

-- Room-level grants include every current and future device in that room.
CREATE TABLE IF NOT EXISTS guest_room_permissions (
  user_id BIGINT REFERENCES app_users(id) ON DELETE CASCADE,
  room_id BIGINT REFERENCES rooms(id) ON DELETE CASCADE,
  PRIMARY KEY (user_id, room_id)
);

-- Backfill ownership and household links for data created before these columns existed.
UPDATE households h
SET owner_id = (
  SELECT u.id FROM app_users u
  WHERE u.role='OWNER' AND u.household_id=h.id
  ORDER BY u.id LIMIT 1
)
WHERE h.owner_id IS NULL
  AND EXISTS (SELECT 1 FROM app_users u WHERE u.role='OWNER' AND u.household_id=h.id);

UPDATE smart_devices d SET household_id=r.household_id
FROM rooms r WHERE d.room_id=r.id AND d.household_id IS NULL;

UPDATE device_groups g SET household_id=r.household_id
FROM rooms r WHERE g.room_id=r.id AND g.household_id IS NULL;

UPDATE scenes SET household_id=(SELECT id FROM households ORDER BY id LIMIT 1)
WHERE household_id IS NULL;
UPDATE automation_rules SET household_id=(SELECT id FROM households ORDER BY id LIMIT 1)
WHERE household_id IS NULL;
UPDATE alerts SET household_id=(SELECT id FROM households ORDER BY id LIMIT 1)
WHERE household_id IS NULL AND user_id IS NOT NULL;
UPDATE energy_records SET household_id=(SELECT id FROM households ORDER BY id LIMIT 1)
WHERE household_id IS NULL;
UPDATE automation_history h SET household_id=r.household_id
FROM automation_rules r WHERE h.rule_id=r.id AND h.household_id IS NULL;

CREATE INDEX IF NOT EXISTS idx_users_household ON app_users(household_id);
CREATE INDEX IF NOT EXISTS idx_rooms_household ON rooms(household_id);
CREATE INDEX IF NOT EXISTS idx_devices_household ON smart_devices(household_id);
CREATE INDEX IF NOT EXISTS idx_rules_household ON automation_rules(household_id);
CREATE INDEX IF NOT EXISTS idx_alerts_household ON alerts(household_id);
CREATE INDEX IF NOT EXISTS idx_energy_household_day ON energy_records(household_id, recorded_at);
CREATE INDEX IF NOT EXISTS idx_subscriptions_household_type ON monitoring_subscriptions(household_id, reading_type);

UPDATE smart_devices SET household_id=(SELECT id FROM households ORDER BY id LIMIT 1)
WHERE household_id IS NULL AND EXISTS (SELECT 1 FROM households);
UPDATE device_groups SET household_id=(SELECT id FROM households ORDER BY id LIMIT 1)
WHERE household_id IS NULL AND EXISTS (SELECT 1 FROM households);

-- Complete migration for legacy unassigned room/device/group rows.
UPDATE rooms SET household_id=(SELECT id FROM households ORDER BY id LIMIT 1)
WHERE household_id IS NULL AND EXISTS (SELECT 1 FROM households);
UPDATE smart_devices SET household_id=(SELECT id FROM households ORDER BY id LIMIT 1)
WHERE household_id IS NULL AND EXISTS (SELECT 1 FROM households);
UPDATE device_groups SET household_id=(SELECT id FROM households ORDER BY id LIMIT 1)
WHERE household_id IS NULL AND EXISTS (SELECT 1 FROM households);

-- Private alerts follow the recipient's actual household, not an arbitrary default household.
UPDATE monitoring_subscriptions ms SET household_id=u.household_id
FROM app_users u WHERE ms.user_id=u.id AND ms.household_id IS NULL;
UPDATE alerts a SET household_id=u.household_id
FROM app_users u WHERE a.user_id=u.id;
