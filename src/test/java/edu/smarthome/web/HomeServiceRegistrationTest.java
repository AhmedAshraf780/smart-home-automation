package edu.smarthome.web;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class HomeServiceRegistrationTest {

  @Test
  void ownerCanAssignAnExistingUnassignedGuestWithoutChangingTheirPassword() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForObject(
        "SELECT COUNT(*) FROM app_users WHERE lower(email)=lower(?)",
        Integer.class, "guest@example.invalid")).thenReturn(1);
    when(db.update(
        "UPDATE app_users SET household_id=?, role=? " +
            "WHERE lower(email)=lower(?) AND role='GUEST' AND household_id IS NULL",
        8L, "MEMBER", "guest@example.invalid")).thenReturn(1);

    service.registerWithPermissions(
        "Existing Guest", "guest@example.invalid", "", "MEMBER", 8L, null, null);

    verify(db).update(
        "UPDATE app_users SET household_id=?, role=? " +
            "WHERE lower(email)=lower(?) AND role='GUEST' AND household_id IS NULL",
        8L, "MEMBER", "guest@example.invalid");
  }

  @Test
  void ownerCannotAttachAnAccountAlreadyAssignedToAHousehold() {
    JdbcTemplate db = mock(JdbcTemplate.class);
    HomeService service = new HomeService(db);
    when(db.queryForObject(
        "SELECT COUNT(*) FROM app_users WHERE lower(email)=lower(?)",
        Integer.class, "guest@example.invalid")).thenReturn(1);
    when(db.update(
        "UPDATE app_users SET household_id=?, role=? " +
            "WHERE lower(email)=lower(?) AND role='GUEST' AND household_id IS NULL",
        8L, "GUEST", "guest@example.invalid")).thenReturn(0);

    assertThrows(IllegalArgumentException.class, () ->
        service.registerWithPermissions(
            "Existing Guest", "guest@example.invalid", "", "GUEST", 8L, null, null));
  }
}
