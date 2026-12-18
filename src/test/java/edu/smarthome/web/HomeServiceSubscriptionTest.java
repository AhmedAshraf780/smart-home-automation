package edu.smarthome.web;

import static org.junit.jupiter.api.Assertions.assertThrows;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;

class HomeServiceSubscriptionTest {
  @Test
  void matchingSubscriptionTargetsItsOwner() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForMap("SELECT type, household_id FROM smart_devices WHERE id=?", 5L))
        .thenReturn(Map.of("type", "SENSOR", "household_id", 4L));
    when(db.queryForList(
        "SELECT * FROM monitoring_subscriptions WHERE enabled=true AND household_id=? " +
            "AND user_id IS NOT NULL AND upper(reading_type)=? ORDER BY id",
        4L, "TEMPERATURE"))
        .thenReturn(List.of(Map.of("name", "Heat", "threshold", 30.0, "comparison", "GT",
            "severity", "WARNING", "user_id", 10L)));
    service.addReading(5L, "TEMPERATURE", 32.0);
    verify(db).update("INSERT INTO alerts(message,severity,user_id,household_id) VALUES (?,?,?,?)",
        "Monitor Heat: TEMPERATURE = 32.0 (threshold GT 30.0)", "WARNING", 10L, 4L);
  }

  @Test
  void acknowledgmentIsScopedToRecipientOrPublicAlert() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    new HomeService(db).acknowledgeAlert(12L, 10L);
    verify(db).update("UPDATE alerts SET status='ACKNOWLEDGED' WHERE id=? AND (" +
        "user_id=? OR (user_id IS NULL AND household_id IN (" +
        "SELECT id FROM households WHERE owner_id=? UNION " +
        "SELECT household_id FROM app_users WHERE id=? AND household_id IS NOT NULL)))",
        12L, 10L, 10L, 10L);
  }
  @Test
  void criticalAlertAlsoReachesOwnersOfRecipientHousehold() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForList("SELECT household_id FROM app_users WHERE id=? AND household_id IS NOT NULL",
        Long.class, 10L)).thenReturn(List.of(4L));
    when(db.queryForList("SELECT id FROM app_users WHERE role='OWNER' AND household_id=? AND id<>? " +
        "UNION SELECT owner_id FROM households WHERE id=? AND owner_id IS NOT NULL AND owner_id<>?",
        Long.class, 4L, 10L, 4L, 10L)).thenReturn(List.of(2L));
    service.addAlert("Danger", "CRITICAL", 10L);
    verify(db).update("INSERT INTO alerts(message,severity,user_id,household_id) VALUES (?,?,?,?)",
        "Danger", "CRITICAL", 10L, 4L);
    verify(db).update("INSERT INTO alerts(message,severity,user_id,household_id) VALUES (?,?,?,?)",
        "Danger", "CRITICAL", 2L, 4L);
  }

  @Test
  void escalationNotifiesOwnerWithoutDuplicatingOriginalRecipient() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForList("UPDATE alerts SET escalated=true,severity='CRITICAL' " +
        "WHERE status='NEW' AND severity='WARNING' AND created_at<CURRENT_TIMESTAMP-INTERVAL '5 minutes' " +
        "RETURNING message,user_id,household_id")).thenReturn(List.of(Map.of("message", "Heat", "user_id", 10L, "household_id", 4L)));
    when(db.queryForList("SELECT id FROM app_users WHERE role='OWNER' AND household_id=? AND id<>? " +
        "UNION SELECT owner_id FROM households WHERE id=? AND owner_id IS NOT NULL AND owner_id<>?",
        Long.class, 4L, 10L, 4L, 10L)).thenReturn(List.of(2L));
    service.escalateOldAlerts();
    verify(db).update("INSERT INTO alerts(message,severity,user_id,household_id) VALUES (?,?,?,?)",
        "Heat", "CRITICAL", 2L, 4L);
    verify(db, never()).update("INSERT INTO alerts(message,severity,user_id,household_id) VALUES (?,?,?,?)",
        "Heat", "CRITICAL", 10L, 4L);
  }

  @Test
  void readingsCannotBeRecordedAgainstLightsOrOtherNonSensors() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForMap("SELECT type, household_id FROM smart_devices WHERE id=?", 5L))
        .thenReturn(Map.of("type", "LIGHT", "household_id", 4L));

    assertThrows(IllegalArgumentException.class,
        () -> service.addReading(5L, "TEMPERATURE", 25.0));
    verify(db, never()).update(
        "INSERT INTO sensor_readings(device_id,reading_type,reading_value) VALUES (?,?,?)",
        5L, "TEMPERATURE", 25.0);
  }
}