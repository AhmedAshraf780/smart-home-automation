BEGIN;

DO $$
DECLARE
  v_h_id BIGINT;
  v_living_id BIGINT;
  v_bed_id BIGINT;
  v_light_id BIGINT;
  v_thermo_id BIGINT;
  v_sensor_id BIGINT;
  v_group_id BIGINT;
  v_scene_id BIGINT;
  v_rule_id BIGINT;
  v_owner_id BIGINT;
BEGIN
  IF current_database() <> 'smart_home_final' THEN
    RAISE EXCEPTION 'Wrong database: %', current_database();
  END IF;

  SELECT id INTO v_h_id FROM households WHERE name='DEMO Smart Home' ORDER BY id LIMIT 1;
  IF v_h_id IS NULL THEN
    INSERT INTO households(name,address) VALUES ('DEMO Smart Home','DEMO Test Address') RETURNING id INTO v_h_id;
  END IF;

  SELECT id INTO v_living_id FROM rooms WHERE name='DEMO Living Room' AND household_id=v_h_id ORDER BY id LIMIT 1;
  IF v_living_id IS NULL THEN
    INSERT INTO rooms(name,floor_name,household_id) VALUES ('DEMO Living Room','Ground Floor',v_h_id) RETURNING id INTO v_living_id;
  END IF;

  SELECT id INTO v_bed_id FROM rooms WHERE name='DEMO Bedroom' AND household_id=v_h_id ORDER BY id LIMIT 1;
  IF v_bed_id IS NULL THEN
    INSERT INTO rooms(name,floor_name,household_id) VALUES ('DEMO Bedroom','First Floor',v_h_id) RETURNING id INTO v_bed_id;
  END IF;

  SELECT id INTO v_light_id FROM smart_devices WHERE name='DEMO Living Light' ORDER BY id LIMIT 1;
  IF v_light_id IS NULL THEN
    INSERT INTO smart_devices(name,type,vendor,room_id,is_on,is_online,power_watts,brightness)
    VALUES ('DEMO Living Light','LIGHT','Vendor A',v_living_id,true,true,10,75) RETURNING id INTO v_light_id;
  END IF;

  SELECT id INTO v_thermo_id FROM smart_devices WHERE name='DEMO Bedroom Thermostat' ORDER BY id LIMIT 1;
  IF v_thermo_id IS NULL THEN
    INSERT INTO smart_devices(name,type,vendor,room_id,is_on,is_online,temperature,power_watts)
    VALUES ('DEMO Bedroom Thermostat','THERMOSTAT','Vendor B',v_bed_id,true,true,23,80) RETURNING id INTO v_thermo_id;
  END IF;

  SELECT id INTO v_sensor_id FROM smart_devices WHERE name='DEMO Temperature Sensor' ORDER BY id LIMIT 1;
  IF v_sensor_id IS NULL THEN
    INSERT INTO smart_devices(name,type,vendor,room_id,is_on,is_online,power_watts)
    VALUES ('DEMO Temperature Sensor','SENSOR','Vendor A',v_living_id,false,true,0) RETURNING id INTO v_sensor_id;
  END IF;

  SELECT id INTO v_group_id FROM device_groups WHERE name='DEMO Ground Floor Group' ORDER BY id LIMIT 1;
  IF v_group_id IS NULL THEN
    INSERT INTO device_groups(name,room_id) VALUES ('DEMO Ground Floor Group',v_living_id) RETURNING id INTO v_group_id;
  END IF;
  INSERT INTO group_devices(group_id,device_id) VALUES (v_group_id,v_light_id) ON CONFLICT DO NOTHING;
  INSERT INTO group_devices(group_id,device_id) VALUES (v_group_id,v_thermo_id) ON CONFLICT DO NOTHING;

  SELECT id INTO v_scene_id FROM scenes WHERE name='DEMO Evening Scene' ORDER BY id LIMIT 1;
  IF v_scene_id IS NULL THEN
    INSERT INTO scenes(name,description) VALUES ('DEMO Evening Scene','Turns on the demo living light and sets the demo thermostat off') RETURNING id INTO v_scene_id;
  END IF;
  INSERT INTO scene_devices(scene_id,device_id,turn_on) VALUES (v_scene_id,v_light_id,true)
    ON CONFLICT(scene_id,device_id) DO UPDATE SET turn_on=EXCLUDED.turn_on;
  INSERT INTO scene_devices(scene_id,device_id,turn_on) VALUES (v_scene_id,v_thermo_id,false)
    ON CONFLICT(scene_id,device_id) DO UPDATE SET turn_on=EXCLUDED.turn_on;

  SELECT id INTO v_rule_id FROM automation_rules WHERE name='DEMO High Temperature Rule' ORDER BY id LIMIT 1;
  IF v_rule_id IS NULL THEN
    INSERT INTO automation_rules(name,condition_text,action_text,enabled)
    VALUES ('DEMO High Temperature Rule','TEMP_GT=99','TURN_OFF_ALL',false);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM sensor_readings WHERE reading_type='TEMPERATURE' AND device_id=v_sensor_id AND reading_value=24.5) THEN
    INSERT INTO sensor_readings(device_id,reading_type,reading_value) VALUES (v_sensor_id,'TEMPERATURE',24.5);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM alerts WHERE message='DEMO: Temperature sensor is working normally') THEN
    INSERT INTO alerts(message,severity,status) VALUES ('DEMO: Temperature sensor is working normally','INFO','NEW');
  END IF;

  IF NOT EXISTS (SELECT 1 FROM energy_records WHERE policy='ECO' AND total_kwh=0.42 AND saved_kwh=0.18) THEN
    INSERT INTO energy_records(policy,total_kwh,saved_kwh) VALUES ('ECO',0.42,0.18);
  END IF;

  SELECT id INTO v_owner_id FROM app_users WHERE role='OWNER' ORDER BY id LIMIT 1;
  IF v_owner_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM monitoring_subscriptions WHERE name='DEMO Heat Warning' AND user_id=v_owner_id) THEN
    INSERT INTO monitoring_subscriptions(name,reading_type,threshold,comparison,severity,enabled,user_id)
    VALUES ('DEMO Heat Warning','TEMPERATURE',30,'GT','WARNING',true,v_owner_id);
  END IF;
END $$;

COMMIT;

SELECT 'households' AS section, count(*) AS demo_rows FROM households WHERE name LIKE 'DEMO%';
SELECT 'rooms' AS section, count(*) AS demo_rows FROM rooms WHERE name LIKE 'DEMO%';
SELECT 'devices' AS section, count(*) AS demo_rows FROM smart_devices WHERE name LIKE 'DEMO%';
SELECT 'groups' AS section, count(*) AS demo_rows FROM device_groups WHERE name LIKE 'DEMO%';
SELECT 'scenes' AS section, count(*) AS demo_rows FROM scenes WHERE name LIKE 'DEMO%';
SELECT 'rules' AS section, count(*) AS demo_rows FROM automation_rules WHERE name LIKE 'DEMO%';
SELECT 'readings' AS section, count(*) AS demo_rows FROM sensor_readings r JOIN smart_devices d ON d.id=r.device_id WHERE d.name LIKE 'DEMO%';
SELECT 'alerts' AS section, count(*) AS demo_rows FROM alerts WHERE message LIKE 'DEMO:%';
SELECT 'energy records' AS section, count(*) AS demo_rows FROM energy_records WHERE total_kwh=0.42 AND saved_kwh=0.18;
