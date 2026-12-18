package edu.smarthome.web;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@TestPropertySource(properties = "spring.task.scheduling.enabled=false")
class PostgresIntegrationTest {

  @Autowired
  JdbcTemplate db;

  @Autowired
  HomeService service;

  @Test
  void completeHomeWorkflowPersistsAndReadsPostgresRows() {
    assertEquals(
      "smart_home_final",
      db.queryForObject("SELECT current_database()", String.class)
    );

    service.addHousehold("IT Household", "Integration Test Address");
    long householdId = db.queryForObject(
      "SELECT id FROM households WHERE name='IT Household' ORDER BY id DESC LIMIT 1",
      Long.class
    );

    service.register(
      "IT Owner",
      "it-owner@example.invalid",
      "temporary-password",
      "OWNER",
      householdId
    );
    Map<String, Object> user = service.login(
      "it-owner@example.invalid",
      "temporary-password"
    );
    assertNotNull(user);
    assertEquals("OWNER", user.get("role"));

    service.addRoom("IT Living Room", "Ground", householdId);
    long roomId = db.queryForObject(
      "SELECT id FROM rooms WHERE name='IT Living Room' ORDER BY id DESC LIMIT 1",
      Long.class
    );

    service.addDevice("IT Light", "LIGHT", "Vendor A", roomId);
    service.addDevice("IT Sensor", "SENSOR", "Vendor B", roomId);
    long lightId = db.queryForObject(
      "SELECT id FROM smart_devices WHERE name='IT Light' ORDER BY id DESC LIMIT 1",
      Long.class
    );
    long sensorId = db.queryForObject(
      "SELECT id FROM smart_devices WHERE name='IT Sensor' ORDER BY id DESC LIMIT 1",
      Long.class
    );

    service.toggleDevice(lightId);
    assertTrue(
      db.queryForObject(
        "SELECT is_on FROM smart_devices WHERE id=?",
        Boolean.class,
        lightId
      )
    );

    service.setDeviceOnline(lightId, false, "Integration test offline");
    assertFalse(
      db.queryForObject(
        "SELECT is_online FROM smart_devices WHERE id=?",
        Boolean.class,
        lightId
      )
    );
    service.setDeviceOnline(lightId, true, "");
    assertTrue(
      db.queryForObject(
        "SELECT is_online FROM smart_devices WHERE id=?",
        Boolean.class,
        lightId
      )
    );

    service.createGroup("IT Child Group", roomId, householdId);
    service.createGroup("IT Parent Group", roomId, householdId);
    long childGroup = db.queryForObject(
      "SELECT id FROM device_groups WHERE name='IT Child Group' ORDER BY id DESC LIMIT 1",
      Long.class
    );
    long parentGroup = db.queryForObject(
      "SELECT id FROM device_groups WHERE name='IT Parent Group' ORDER BY id DESC LIMIT 1",
      Long.class
    );
    service.addDeviceToGroup(childGroup, lightId);
    service.addGroupToGroup(parentGroup, childGroup);
    service.runGroup(parentGroup, true);
    assertTrue(
      db.queryForObject(
        "SELECT is_on FROM smart_devices WHERE id=?",
        Boolean.class,
        lightId
      )
    );

    service.createScene("IT Scene", "Integration test scene", householdId);
    long sceneId = db.queryForObject(
      "SELECT id FROM scenes WHERE name='IT Scene' ORDER BY id DESC LIMIT 1",
      Long.class
    );
    service.addSceneDevice(sceneId, lightId, false);
    service.runScene(sceneId);
    assertFalse(
      db.queryForObject(
        "SELECT is_on FROM smart_devices WHERE id=?",
        Boolean.class,
        lightId
      )
    );

    service.addRule("IT Rule", "ALWAYS", "TURN_ON_ALL", householdId);
    long ruleId = db.queryForObject(
      "SELECT id FROM automation_rules WHERE name='IT Rule' ORDER BY id DESC LIMIT 1",
      Long.class
    );
    service.runRule(ruleId);
    assertEquals(
      1,
      db.queryForObject(
        "SELECT COUNT(*) FROM automation_history WHERE rule_id=? AND result='SUCCESS'",
        Integer.class,
        ruleId
      )
    );

    service.addSubscription("IT Hot Alert", "TEMPERATURE", 30, "GT", "WARNING",
        ((Number) user.get("id")).longValue(), householdId);
    service.addReading(sensorId, "TEMPERATURE", 37.5);
    assertTrue(
      db.queryForObject(
        "SELECT COUNT(*) FROM sensor_readings WHERE device_id=? AND reading_value=37.5",
        Integer.class,
        sensorId
      ) > 0
    );
    assertTrue(
      db.queryForObject(
        "SELECT COUNT(*) FROM alerts WHERE message LIKE '%IT Hot Alert%'",
        Integer.class
      ) > 0
    );

    service.addAlert("IT acknowledge me", "WARNING", null, householdId);
    long alertId = db.queryForObject(
      "SELECT id FROM alerts WHERE message='IT acknowledge me' ORDER BY id DESC LIMIT 1",
      Long.class
    );
    service.acknowledgeAlert(alertId, ((Number) user.get("id")).longValue());
    assertEquals(
      "ACKNOWLEDGED",
      db.queryForObject(
        "SELECT status FROM alerts WHERE id=?",
        String.class,
        alertId
      )
    );

    service.setPolicy("ECO", householdId);
    assertTrue(
      db.queryForObject(
        "SELECT COUNT(*) FROM energy_records WHERE policy='ECO'",
        Integer.class
      ) > 0
    );

    Map<String, Object> dashboard = service.dashboard();
    assertTrue(((Number) dashboard.get("households")).intValue() > 0);
    assertTrue(((Number) dashboard.get("smart_devices")).intValue() >= 2);
  }

  @Test
  void rejectsNestedGroupCycles() {
    service.createGroup("IT Cycle A", 0);
    service.createGroup("IT Cycle B", 0);
    long a = db.queryForObject(
      "SELECT id FROM device_groups WHERE name='IT Cycle A' ORDER BY id DESC LIMIT 1",
      Long.class
    );
    long b = db.queryForObject(
      "SELECT id FROM device_groups WHERE name='IT Cycle B' ORDER BY id DESC LIMIT 1",
      Long.class
    );
    service.addGroupToGroup(a, b);
    assertThrows(IllegalArgumentException.class, () ->
      service.addGroupToGroup(b, a)
    );
  }

  @Test
  void guestRoomAndDeviceGrantsAndHouseholdIsolationWork() {
    service.addHousehold("IT Household A", "Address A");
    long householdA = db.queryForObject(
        "SELECT id FROM households WHERE name='IT Household A' ORDER BY id DESC LIMIT 1", Long.class);
    service.addHousehold("IT Household B", "Address B");
    long householdB = db.queryForObject(
        "SELECT id FROM households WHERE name='IT Household B' ORDER BY id DESC LIMIT 1", Long.class);

    service.addRoom("IT A Living", "Ground", householdA);
    service.addRoom("IT A Bedroom", "First", householdA);
    service.addRoom("IT B Living", "Ground", householdB);
    long roomA = db.queryForObject("SELECT id FROM rooms WHERE name='IT A Living' ORDER BY id DESC LIMIT 1", Long.class);
    long roomA2 = db.queryForObject("SELECT id FROM rooms WHERE name='IT A Bedroom' ORDER BY id DESC LIMIT 1", Long.class);
    long roomB = db.queryForObject("SELECT id FROM rooms WHERE name='IT B Living' ORDER BY id DESC LIMIT 1", Long.class);

    service.addDevice("IT A Room Light", "LIGHT", "Vendor A", roomA);
    service.addDevice("IT A Bedroom Light", "LIGHT", "Vendor A", roomA2);
    service.addDevice("IT B Light", "LIGHT", "Vendor B", roomB);
    long roomDevice = db.queryForObject("SELECT id FROM smart_devices WHERE name='IT A Room Light'", Long.class);
    long individuallyGranted = db.queryForObject("SELECT id FROM smart_devices WHERE name='IT A Bedroom Light'", Long.class);
    long outsideDevice = db.queryForObject("SELECT id FROM smart_devices WHERE name='IT B Light'", Long.class);

    service.registerWithPermissions("IT Guest", "it-guest@example.invalid", "temporary-password",
        "GUEST", householdA, List.of(individuallyGranted), List.of(roomA));
    long guestId = db.queryForObject("SELECT id FROM app_users WHERE email='it-guest@example.invalid'", Long.class);

    List<Long> allowed = service.allowedGuestDevices(guestId);
    List<Long> allowedRooms = service.allowedGuestRooms(guestId);
    assertTrue(allowedRooms.contains(roomA));
    assertTrue(allowedRooms.contains(roomA2));
    assertFalse(allowedRooms.contains(roomB));
    assertTrue(allowed.contains(roomDevice));
    assertTrue(allowed.contains(individuallyGranted));
    assertFalse(allowed.contains(outsideDevice));
    assertFalse(service.canAccessDevice(guestId, outsideDevice));

    service.createGroup("IT A Group", roomA, householdA);
    service.createGroup("IT B Group", roomB, householdB);
    long groupA = db.queryForObject("SELECT id FROM device_groups WHERE name='IT A Group'", Long.class);
    long groupB = db.queryForObject("SELECT id FROM device_groups WHERE name='IT B Group'", Long.class);
    assertThrows(IllegalArgumentException.class, () -> service.addGroupToGroup(groupA, groupB));
  }
}
