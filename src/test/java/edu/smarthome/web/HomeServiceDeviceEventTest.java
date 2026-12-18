package edu.smarthome.web;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;

class HomeServiceDeviceEventTest {
  @Test
  void offlineEventRunsMatchingRuleAndRecordsHistory() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForMap("SELECT household_id, is_online FROM smart_devices WHERE id=?", 5L))
        .thenReturn(Map.of("household_id", 11L, "is_online", true));
    when(db.queryForList("SELECT * FROM automation_rules WHERE enabled=true AND condition_text=? " +
        "AND household_id=? ORDER BY id", "DEVICE_OFFLINE=5", 11L))
        .thenReturn(List.of(Map.of("id", 7L, "name", "Backup", "action_text", "TURN_ON_ALL",
            "household_id", 11L)));
    when(db.queryForList("SELECT id FROM smart_devices WHERE is_online=true AND household_id=11 AND type<>'SENSOR' ORDER BY id", Long.class)).thenReturn(List.of());
    service.setDeviceOnline(5L, false, "Test fault");
    verify(db).queryForList("SELECT id FROM smart_devices WHERE is_online=true AND household_id=11 AND type<>'SENSOR' ORDER BY id", Long.class);
    verify(db).update("INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
        7L, "Backup", "SUCCESS", "Device event: DEVICE_OFFLINE=5", 11L);
  }

  @Test
  void temperatureRulesUseLatestReadingFromTheirOwnHousehold() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForList("SELECT * FROM automation_rules WHERE enabled=true"))
        .thenReturn(List.of(
            Map.of("id", 1L, "name", "House A heat", "condition_text", "TEMP_GT=30",
                "action_text", "TURN_OFF_ALL", "household_id", 11L),
            Map.of("id", 2L, "name", "House B heat", "condition_text", "TEMP_GT=30",
                "action_text", "TURN_OFF_ALL", "household_id", 22L)));
    String readingSql = "SELECT sr.reading_value FROM sensor_readings sr " +
        "JOIN smart_devices d ON d.id=sr.device_id " +
        "WHERE upper(sr.reading_type)='TEMPERATURE' AND d.household_id=? " +
        "ORDER BY sr.recorded_at DESC LIMIT 1";
    when(db.queryForList(readingSql, Double.class, 11L)).thenReturn(List.of(32.0));
    when(db.queryForList(readingSql, Double.class, 22L)).thenReturn(List.of(24.0));
    when(db.queryForObject(
        "SELECT COUNT(*) FROM automation_history WHERE rule_id=? AND executed_at>=date_trunc('minute',CURRENT_TIMESTAMP)",
        Integer.class, 1L)).thenReturn(0);
    when(db.queryForList(
        "SELECT id FROM smart_devices WHERE is_online=true AND household_id=11 ORDER BY id",
        Long.class)).thenReturn(List.of());

    service.evaluateRules();

    verify(db).queryForList(readingSql, Double.class, 11L);
    verify(db).queryForList(readingSql, Double.class, 22L);
    verify(db).update(
        "INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
        1L, "House A heat", "SUCCESS", "Automatic condition: TEMP_GT=30", 11L);
    verify(db, never()).update(
        "INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
        2L, "House B heat", "SUCCESS", "Automatic condition: TEMP_GT=30", 22L);
  }

  @Test
  void invalidConditionIsRecordedAsFailedInsteadOfBeingIgnored() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForList("SELECT * FROM automation_rules WHERE enabled=true"))
        .thenReturn(List.of(Map.of("id", 9L, "name", "Broken temperature rule",
            "condition_text", "TEMP_GT=not-a-number", "action_text", "TURN_OFF_ALL",
            "household_id", 11L)));
    when(db.queryForObject(
        "SELECT COUNT(*) FROM automation_history WHERE rule_id=? AND executed_at>=date_trunc('minute',CURRENT_TIMESTAMP)",
        Integer.class, 9L)).thenReturn(0);

    service.evaluateRules();

    verify(db).update(
        "INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
        9L, "Broken temperature rule", "FAILED",
        "Condition evaluation failed (TEMP_GT=NOT-A-NUMBER): For input string: \"NOT-A-NUMBER\"",
        11L);
  }

  @Test
  void missingTemperatureReadingDoesNotCreateAFailure() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForList("SELECT * FROM automation_rules WHERE enabled=true"))
        .thenReturn(List.of(Map.of("id", 10L, "name", "No reading yet",
            "condition_text", "TEMP_GT=30", "action_text", "TURN_OFF_ALL",
            "household_id", 11L)));
    String readingSql = "SELECT sr.reading_value FROM sensor_readings sr " +
        "JOIN smart_devices d ON d.id=sr.device_id " +
        "WHERE upper(sr.reading_type)='TEMPERATURE' AND d.household_id=? " +
        "ORDER BY sr.recorded_at DESC LIMIT 1";
    when(db.queryForList(readingSql, Double.class, 11L)).thenReturn(List.of());

    service.evaluateRules();

    verify(db, never()).update(
        "INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
        10L, "No reading yet", "FAILED", "Condition evaluation failed (TEMP_GT=30)", 11L);
    verify(db, never()).update(
        "INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
        10L, "No reading yet", "SUCCESS", "Automatic condition: TEMP_GT=30", 11L);
  }

  @Test
  void repeatedOfflineStateDoesNotTriggerRule() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForMap("SELECT household_id, is_online FROM smart_devices WHERE id=?", 5L))
        .thenReturn(Map.of("household_id", 11L, "is_online", false));
    service.setDeviceOnline(5L, false, "Test fault");
    verify(db, never()).queryForList("SELECT * FROM automation_rules WHERE enabled=true AND condition_text=? " +
        "AND household_id=? ORDER BY id", "DEVICE_OFFLINE=5", 11L);
  }

  @Test
  void observerCreatesAlertInsideTheEventHousehold() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForMap("SELECT household_id, is_online FROM smart_devices WHERE id=?", 5L))
        .thenReturn(Map.of("household_id", 22L, "is_online", false));
    service.setDeviceOnline(5L, true, "");

    verify(db).update("INSERT INTO alerts(message,severity,user_id,household_id) VALUES (?,?,?,?)",
        "Device 5 is back online", "INFO", null, 22L);
  }
}