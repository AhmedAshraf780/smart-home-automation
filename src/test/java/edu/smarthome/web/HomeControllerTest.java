package edu.smarthome.web;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = HomeController.class, excludeFilters = @ComponentScan.Filter(
    type = FilterType.ASSIGNABLE_TYPE, classes = CsrfProtectionFilter.class))
class HomeControllerTest {

  @Autowired
  MockMvc mvc;

  @MockBean
  HomeService service;

  @Test
  void dashboardRequiresLogin() throws Exception {
    mvc
      .perform(get("/"))
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/login"));
  }

  @Test
  void firstRegistrationBecomesOwner() throws Exception {
    when(service.count("app_users")).thenReturn(0);
    mvc
      .perform(
        post("/register")
          .param("name", "Test Owner")
          .param("email", "owner-test@example.invalid")
          .param("password", "test-password")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/login"));
    verify(service).register(
      "Test Owner",
      "owner-test@example.invalid",
      "test-password",
      "OWNER",
      0L
    );
  }

  @Test
  void laterRegistrationBecomesGuest() throws Exception {
    when(service.count("app_users")).thenReturn(1);
    mvc
      .perform(
        post("/register")
          .param("name", "Test Guest")
          .param("email", "guest-test@example.invalid")
          .param("password", "test-password")
          .param("householdId", "999")
      )
      .andExpect(status().is3xxRedirection());
    verify(service).register(
      "Test Guest",
      "guest-test@example.invalid",
      "test-password",
      "GUEST",
      0L
    );
  }

  @Test
  void successfulLoginRedirectsToDashboard() throws Exception {
    when(service.login("owner@example.invalid", "test-password")).thenReturn(
      Map.of("id", 7L, "name", "Owner", "role", "OWNER", "household_id", 2L)
    );
    mvc
      .perform(
        post("/login")
          .param("email", "owner@example.invalid")
          .param("password", "test-password")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/"));
  }

  @Test
  void invalidLoginShowsError() throws Exception {
    when(service.login("bad@example.invalid", "wrong")).thenReturn(null);
    mvc
      .perform(
        post("/login")
          .param("email", "bad@example.invalid")
          .param("password", "wrong")
      )
      .andExpect(status().isOk())
      .andExpect(view().name("login"))
      .andExpect(model().attribute("error", "Email or password is incorrect"));
  }

  @Test
  void guestCannotCreateRoom() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 9L);
    s.setAttribute("role", "GUEST");
    mvc
      .perform(
        post("/rooms").session(s).param("name", "Blocked").param("floor", "1")
      )
      .andExpect(status().is3xxRedirection());
    verify(service, never()).addRoom(anyString(), anyString(), anyLong());
  }

  @Test
  void memberCanCreateRoom() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 10L);
    s.setAttribute("role", "MEMBER");
    when(service.canAccessHousehold(10L, 3L)).thenReturn(true);
    mvc
      .perform(
        post("/rooms")
          .session(s)
          .param("name", "Living Room")
          .param("floor", "Ground")
          .param("householdId", "3")
      )
      .andExpect(status().is3xxRedirection());
    verify(service).addRoom("Living Room", "Ground", 3L, 10L);
  }

  @Test
  void memberCannotControlDeviceFromAnotherHousehold() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 10L);
    s.setAttribute("role", "MEMBER");
    when(service.canAccessDevice(10L, 55L)).thenReturn(false);
    mvc.perform(post("/devices/55/toggle").session(s))
        .andExpect(status().is3xxRedirection());
    verify(service, never()).toggleDevice(55L);
  }

  @Test
  void memberCannotCreateRoomInAnotherHousehold() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 10L);
    s.setAttribute("role", "MEMBER");
    when(service.canAccessHousehold(10L, 8L)).thenReturn(false);
    mvc.perform(post("/rooms").session(s).param("name", "Foreign Room")
        .param("floor", "1").param("householdId", "8"))
        .andExpect(status().is3xxRedirection());
    verify(service, never()).addRoom(anyString(), anyString(), anyLong(), anyLong());
  }

  @Test
  void guestCanAcknowledgeAlert() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 9L);
    s.setAttribute("role", "GUEST");
    mvc
      .perform(post("/alerts/12/ack").session(s))
      .andExpect(status().is3xxRedirection());
    verify(service).acknowledgeAlert(12L, 9L);
  }
  @Test
  void guestCanToggleOnlyAssignedDevice() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 9L);
    s.setAttribute("role", "GUEST");
    when(service.canAccessDevice(9L, 11L)).thenReturn(true);
    when(service.canAccessDevice(9L, 12L)).thenReturn(true);
    when(service.allowedGuestDevices(9L)).thenReturn(java.util.List.of(11L));
    mvc.perform(post("/devices/11/toggle").session(s)).andExpect(status().is3xxRedirection());
    mvc.perform(post("/devices/12/toggle").session(s)).andExpect(status().is3xxRedirection());
    verify(service).toggleDevice(11L);
    verify(service, never()).toggleDevice(12L);
  }
  @Test
  void memberCanDisableRuleButGuestCannot() throws Exception {
    MockHttpSession member = new MockHttpSession();
    member.setAttribute("userId", 10L);
    member.setAttribute("role", "MEMBER");
    MockHttpSession guest = new MockHttpSession();
    guest.setAttribute("userId", 9L);
    guest.setAttribute("role", "GUEST");
    when(service.canAccessRule(10L, 3L)).thenReturn(true);
    mvc.perform(post("/rules/3/enabled").session(member).param("enabled", "false"))
        .andExpect(status().is3xxRedirection());
    mvc.perform(post("/rules/3/enabled").session(guest).param("enabled", "true"))
        .andExpect(status().is3xxRedirection());
    verify(service).setRuleEnabled(3L, false);
    verify(service, never()).setRuleEnabled(3L, true);
  }
  @Test
  void subscriptionUsesLoggedInUserAndSelectedHousehold() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 10L);
    s.setAttribute("role", "MEMBER");
    when(service.canAccessHousehold(10L, 4L)).thenReturn(true);
    mvc.perform(post("/subscriptions").session(s).param("name", "Heat")
        .param("type", "TEMPERATURE").param("threshold", "30")
        .param("comparison", "GT").param("severity", "WARNING")
        .param("householdId", "4"))
        .andExpect(status().is3xxRedirection());
    verify(service).addSubscription("Heat", "TEMPERATURE", 30.0, "GT", "WARNING", 10L, 4L);
  }

  @Test
  void energyPolicyUsesOnlyTheSelectedHousehold() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 10L);
    s.setAttribute("role", "MEMBER");
    when(service.canAccessHousehold(10L, 4L)).thenReturn(true);
    mvc.perform(post("/energy").session(s).param("policy", "ECO").param("householdId", "4"))
        .andExpect(status().is3xxRedirection());
    verify(service).setPolicyForUser("ECO", 10L, 4L);
  }

  @Test
  void memberCannotDeleteDeviceFromAnotherHousehold() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 10L);
    s.setAttribute("role", "MEMBER");
    when(service.canAccessDevice(10L, 55L)).thenReturn(false);
    mvc.perform(post("/devices/55/delete").session(s))
        .andExpect(status().is3xxRedirection());
    verify(service, never()).deleteDevice(55L);
  }

  @Test
  void loginLocksAfterFiveFailedAttempts() throws Exception {
    when(service.login("locked@example.invalid", "wrong")).thenReturn(null);
    for (int i = 0; i < 5; i++) {
      mvc.perform(post("/login").param("email", "locked@example.invalid").param("password", "wrong"))
          .andExpect(status().isOk());
    }
    mvc.perform(post("/login").param("email", "locked@example.invalid").param("password", "wrong"))
        .andExpect(status().isOk())
        .andExpect(model().attribute("error", "Too many attempts. Please try again in a few minutes."));
    verify(service, times(5)).login("locked@example.invalid", "wrong");
  }

  @Test
  void allSectionPagesRequireLogin() throws Exception {
    for (String path : java.util.List.of(
        "/households", "/devices", "/groups", "/automation", "/monitoring", "/energy")) {
      mvc.perform(get(path))
          .andExpect(status().is3xxRedirection())
          .andExpect(redirectedUrl("/login"));
    }
  }

  @Test
  void signedInOwnerCanRenderEverySectionPage() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 1L);
    s.setAttribute("userName", "Alice");
    s.setAttribute("role", "OWNER");
    s.setAttribute(CsrfProtectionFilter.TOKEN_ATTRIBUTE, "test-csrf-token");
    when(service.dashboard(1L)).thenReturn(Map.of(
        "households", 1, "app_users", 2, "rooms", 2,
        "smart_devices", 3, "online", 3,
        "baselineKwh", 2.4, "todayKwh", 1.8, "savedKwh", 0.6));
    when(service.userActiveAlerts(1L)).thenReturn(1);
    when(service.householdIdsForSql(1L)).thenReturn("1");
    when(service.rows(anyString())).thenReturn(java.util.List.of());
    when(service.userAlerts(1L)).thenReturn(java.util.List.of());
    when(service.userSubscriptions(1L)).thenReturn(java.util.List.of());
    when(service.dailyEnergyReports(1L)).thenReturn(java.util.List.of());

    mvc.perform(get("/").session(s)).andExpect(status().isOk()).andExpect(view().name("index"));
    mvc.perform(get("/households").session(s)).andExpect(status().isOk()).andExpect(view().name("households"));
    mvc.perform(get("/devices").session(s)).andExpect(status().isOk()).andExpect(view().name("devices"));
    mvc.perform(get("/groups").session(s)).andExpect(status().isOk()).andExpect(view().name("groups"));
    mvc.perform(get("/automation").session(s)).andExpect(status().isOk()).andExpect(view().name("automation"));
    mvc.perform(get("/monitoring").session(s)).andExpect(status().isOk()).andExpect(view().name("monitoring"));
    mvc.perform(get("/energy").session(s)).andExpect(status().isOk()).andExpect(view().name("energy"));
  }

  @Test
  void ackRejectsExternalReturnToUrl() throws Exception {
    MockHttpSession s = new MockHttpSession();
    s.setAttribute("userId", 9L);
    s.setAttribute("role", "GUEST");
    mvc.perform(post("/alerts/12/ack").session(s).param("returnTo", "https://evil.example"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/monitoring"));
    verify(service).acknowledgeAlert(12L, 9L);
  }
}
