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
        .thenReturn(Map.of("is_online", true));
    when(db.queryForList("SELECT * FROM automation_rules WHERE enabled=true AND condition_text=? " +
        "AND household_id=(SELECT household_id FROM smart_devices WHERE id=?) ORDER BY id",
        "DEVICE_OFFLINE=5", 5L))
        .thenReturn(List.of(Map.of("id", 7L, "name", "Backup", "action_text", "TURN_ON_ALL")));
    when(db.queryForList("SELECT id FROM smart_devices WHERE is_online=true AND type<>'SENSOR' ORDER BY id", Long.class)).thenReturn(List.of());
    service.setDeviceOnline(5L, false, "Test fault");
    verify(db).queryForList("SELECT id FROM smart_devices WHERE is_online=true AND type<>'SENSOR' ORDER BY id", Long.class);
    verify(db).update("INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
        7L, "Backup", "SUCCESS", "Device event: DEVICE_OFFLINE=5", null);
  }

  @Test
  void repeatedOfflineStateDoesNotTriggerRule() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForMap("SELECT household_id, is_online FROM smart_devices WHERE id=?", 5L))
        .thenReturn(Map.of("is_online", false));
    service.setDeviceOnline(5L, false, "Test fault");
    verify(db, never()).queryForList("SELECT * FROM automation_rules WHERE enabled=true AND condition_text=? " +
        "AND household_id=(SELECT household_id FROM smart_devices WHERE id=?) ORDER BY id", "DEVICE_OFFLINE=5", 5L);
  }
}