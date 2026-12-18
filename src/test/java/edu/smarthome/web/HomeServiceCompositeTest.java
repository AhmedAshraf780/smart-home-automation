package edu.smarthome.web;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;

class HomeServiceCompositeTest {

  @Test
  void groupBuildsNestedCompositeAndTurnsDevicesOnAndOff() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);

    String deviceSql = "SELECT d.* FROM smart_devices d JOIN group_devices gd ON d.id=gd.device_id " +
        "WHERE gd.group_id=? AND d.household_id=? AND d.is_online=true ORDER BY d.id";
    String childSql = "SELECT gg.child_group_id FROM group_groups gg " +
        "JOIN device_groups child ON child.id=gg.child_group_id " +
        "WHERE gg.parent_group_id=? AND child.household_id=? ORDER BY gg.child_group_id";
    String eventSql = "SELECT * FROM automation_rules WHERE enabled=true AND condition_text=? " +
        "AND household_id=? ORDER BY id";

    when(db.queryForObject("SELECT household_id FROM device_groups WHERE id=?", Long.class, 1L))
        .thenReturn(11L);
    when(db.queryForList(deviceSql, 1L, 11L)).thenReturn(List.of());
    when(db.queryForList(deviceSql, 2L, 11L))
        .thenReturn(List.of(Map.of("id", 5L, "name", "Living Light", "type", "LIGHT",
            "vendor", "Vendor A", "is_on", false)))
        .thenReturn(List.of(Map.of("id", 5L, "name", "Living Light", "type", "LIGHT",
            "vendor", "Vendor A", "is_on", true)));
    when(db.queryForList(childSql, Long.class, 1L, 11L)).thenReturn(List.of(2L));
    when(db.queryForList(childSql, Long.class, 2L, 11L)).thenReturn(List.of());
    when(db.queryForList(eventSql, "DEVICE_ON=5", 11L)).thenReturn(List.of());
    when(db.queryForList(eventSql, "DEVICE_OFF=5", 11L)).thenReturn(List.of());
    when(db.update("UPDATE smart_devices SET is_on=? WHERE id=? AND is_online=true AND is_on<>?",
        true, 5L, true)).thenReturn(1);
    when(db.update("UPDATE smart_devices SET is_on=? WHERE id=? AND is_online=true AND is_on<>?",
        false, 5L, false)).thenReturn(1);

    service.runGroup(1L, true);
    service.runGroup(1L, false);

    verify(db, times(2)).queryForList(deviceSql, 1L, 11L);
    verify(db, times(2)).queryForList(deviceSql, 2L, 11L);
    verify(db, times(2)).queryForList(childSql, Long.class, 1L, 11L);
    verify(db, times(2)).queryForList(childSql, Long.class, 2L, 11L);
    verify(db).update("UPDATE smart_devices SET is_on=? WHERE id=? AND is_online=true AND is_on<>?",
        true, 5L, true);
    verify(db).update("UPDATE smart_devices SET is_on=? WHERE id=? AND is_online=true AND is_on<>?",
        false, 5L, false);
  }
}
