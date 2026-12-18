package edu.smarthome.web;

import edu.smarthome.patterns.singleton.SmartHomeHub;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class HomeController {

  private static final Set<String> ALLOWED_PAGES = Set.of(
    "/",
    "/households",
    "/devices",
    "/groups",
    "/automation",
    "/monitoring",
    "/energy"
  );

  private final HomeService service;
  private final Map<String, Integer> failedLoginAttempts = new ConcurrentHashMap<>();
  private final Map<String, Long> loginLockedUntil = new ConcurrentHashMap<>();

  public HomeController(HomeService service) {
    this.service = service;
  }

  @GetMapping("/login")
  public String loginPage(HttpSession session, Model model) {
    model.addAttribute("csrfToken", session.getAttribute(CsrfProtectionFilter.TOKEN_ATTRIBUTE));
    return "login";
  }

  @PostMapping("/login")
  public String login(
    @RequestParam String email,
    @RequestParam String password,
    HttpSession session,
    HttpServletRequest request,
    Model model
  ) {
    String key = request.getRemoteAddr() + ":" + email.trim().toLowerCase(Locale.ROOT);
    long now = System.currentTimeMillis();
    Long lockedUntil = loginLockedUntil.get(key);
    if (lockedUntil != null && lockedUntil > now) {
      model.addAttribute("error", "Too many attempts. Please try again in a few minutes.");
      model.addAttribute("csrfToken", session.getAttribute(CsrfProtectionFilter.TOKEN_ATTRIBUTE));
      return "login";
    }

    Map<String, Object> user = service.login(email, password);
    if (user == null) {
      int attempts = failedLoginAttempts.merge(key, 1, Integer::sum);
      if (attempts >= 5) {
        loginLockedUntil.put(key, now + 5 * 60 * 1000L);
        failedLoginAttempts.remove(key);
      }
      model.addAttribute("error", "Email or password is incorrect");
      model.addAttribute("csrfToken", session.getAttribute(CsrfProtectionFilter.TOKEN_ATTRIBUTE));
      return "login";
    }

    failedLoginAttempts.remove(key);
    loginLockedUntil.remove(key);
    session.invalidate();
    HttpSession authenticatedSession = request.getSession(true);
    authenticatedSession.setAttribute(
      CsrfProtectionFilter.TOKEN_ATTRIBUTE,
      UUID.randomUUID().toString()
    );
    authenticatedSession.setAttribute("userId", user.get("id"));
    authenticatedSession.setAttribute("userName", user.get("name"));
    authenticatedSession.setAttribute("role", user.get("role"));
    authenticatedSession.setAttribute("householdId", user.get("household_id"));
    return "redirect:/";
  }

  @PostMapping("/register")
  public String register(
    @RequestParam String name,
    @RequestParam String email,
    @RequestParam String password,
    RedirectAttributes ra
  ) {
    String role = service.count("app_users") == 0 ? "OWNER" : "GUEST";
    service.register(name, email, password, role, 0L);
    ra.addFlashAttribute("flash", "Account created as " + role + ". Please sign in.");
    return "redirect:/login";
  }

  @PostMapping("/logout")
  public String logout(HttpSession s) {
    s.invalidate();
    return "redirect:/login";
  }

  private void populateCommon(Model model, HttpSession session, String activePage) {
    long userId = userId(session);
    model.addAttribute("csrfToken", session.getAttribute(CsrfProtectionFilter.TOKEN_ATTRIBUTE));
    model.addAttribute("userName", session.getAttribute("userName"));
    model.addAttribute("role", session.getAttribute("role"));
    model.addAttribute("activePage", activePage);
    Map<String, Object> stats = new HashMap<>(service.dashboard(userId));
    stats.put("activeAlerts", service.userActiveAlerts(userId));
    model.addAttribute("stats", stats);
  }

  private List<Map<String, Object>> queryHouseholds(String householdIds) {
    return service.rows(
      "SELECT * FROM households WHERE id IN (" + householdIds + ") ORDER BY id DESC"
    );
  }

  private List<Map<String, Object>> queryRooms(
    String householdIds,
    boolean guest,
    String guestRoomIds
  ) {
    return service.rows(
      "SELECT r.*, h.name household_name FROM rooms r LEFT JOIN households h ON h.id=r.household_id " +
      "WHERE r.household_id IN (" + householdIds + ")" +
      (guest ? " AND r.id IN (" + guestRoomIds + ")" : "") +
      " ORDER BY r.id DESC"
    );
  }

  private List<Map<String, Object>> queryDevices(
    String householdIds,
    boolean guest,
    String guestDeviceIds
  ) {
    return service.rows(
      "SELECT d.*, r.name room_name, d.household_id FROM smart_devices d LEFT JOIN rooms r ON r.id=d.room_id " +
      "WHERE d.household_id IN (" + householdIds + ")" +
      (guest ? " AND d.id IN (" + guestDeviceIds + ")" : "") +
      " ORDER BY d.id DESC"
    );
  }

  private List<Map<String, Object>> queryGroups(String householdIds) {
    return service.rows(
      "SELECT g.*, r.name room_name FROM device_groups g LEFT JOIN rooms r ON r.id=g.room_id " +
      "WHERE g.household_id IN (" + householdIds + ") ORDER BY g.id DESC"
    );
  }

  private List<Map<String, Object>> queryScenes(String householdIds) {
    return service.rows(
      "SELECT * FROM scenes WHERE household_id IN (" + householdIds + ") ORDER BY id DESC"
    );
  }

  @GetMapping("/")
  public String home(Model model, HttpSession session) {
    if (!signed(session)) return "redirect:/login";
    populateCommon(model, session, "dashboard");
    long userId = userId(session);
    String householdIds = service.householdIdsForSql(userId);
    boolean guest = "GUEST".equals(session.getAttribute("role"));
    List<Long> allowedDevices = guest ? service.allowedGuestDevices(userId) : List.of();
    String guestDeviceIds = service.idsForSql(allowedDevices);

    model.addAttribute("allowedGuestDevices", allowedDevices);
    model.addAttribute("hub", SmartHomeHub.getInstance().snapshot());
    model.addAttribute("households", queryHouseholds(householdIds));
    model.addAttribute("devices", queryDevices(householdIds, guest, guestDeviceIds));
    List<Map<String, Object>> allAlerts = service.userAlerts(userId);
    model.addAttribute("recentAlerts", allAlerts.size() > 5 ? allAlerts.subList(0, 5) : allAlerts);
    model.addAttribute(
      "history",
      service.rows(
        "SELECT * FROM automation_history WHERE household_id IN (" +
        householdIds +
        ") ORDER BY id DESC LIMIT 5"
      )
    );
    return "index";
  }

  @GetMapping("/households")
  public String householdsPage(Model model, HttpSession session) {
    if (!signed(session)) return "redirect:/login";
    populateCommon(model, session, "households");
    long userId = userId(session);
    String householdIds = service.householdIdsForSql(userId);
    boolean guest = "GUEST".equals(session.getAttribute("role"));
    List<Long> allowedDevices = guest ? service.allowedGuestDevices(userId) : List.of();
    List<Long> allowedRooms = guest ? service.allowedGuestRooms(userId) : List.of();

    model.addAttribute("households", queryHouseholds(householdIds));
    model.addAttribute(
      "users",
      service.rows(
        "SELECT u.*, h.name household_name FROM app_users u LEFT JOIN households h ON h.id=u.household_id " +
        "WHERE u.household_id IN (" + householdIds + ") ORDER BY u.id DESC"
      )
    );
    model.addAttribute("rooms", queryRooms(householdIds, guest, service.idsForSql(allowedRooms)));
    model.addAttribute(
      "devices",
      queryDevices(householdIds, guest, service.idsForSql(allowedDevices))
    );
    return "households";
  }

  @GetMapping("/devices")
  public String devicesPage(Model model, HttpSession session) {
    if (!signed(session)) return "redirect:/login";
    populateCommon(model, session, "devices");
    long userId = userId(session);
    String householdIds = service.householdIdsForSql(userId);
    boolean guest = "GUEST".equals(session.getAttribute("role"));
    List<Long> allowedDevices = guest ? service.allowedGuestDevices(userId) : List.of();
    List<Long> allowedRooms = guest ? service.allowedGuestRooms(userId) : List.of();

    model.addAttribute("allowedGuestDevices", allowedDevices);
    model.addAttribute("allowedGuestRooms", allowedRooms);
    model.addAttribute("households", queryHouseholds(householdIds));
    model.addAttribute("rooms", queryRooms(householdIds, guest, service.idsForSql(allowedRooms)));
    model.addAttribute(
      "devices",
      queryDevices(householdIds, guest, service.idsForSql(allowedDevices))
    );
    return "devices";
  }

  @GetMapping("/groups")
  public String groupsPage(Model model, HttpSession session) {
    if (!signed(session)) return "redirect:/login";
    populateCommon(model, session, "groups");
    long userId = userId(session);
    String householdIds = service.householdIdsForSql(userId);
    boolean guest = "GUEST".equals(session.getAttribute("role"));
    List<Long> allowedDevices = guest ? service.allowedGuestDevices(userId) : List.of();
    List<Long> allowedRooms = guest ? service.allowedGuestRooms(userId) : List.of();

    model.addAttribute("households", queryHouseholds(householdIds));
    model.addAttribute("rooms", queryRooms(householdIds, guest, service.idsForSql(allowedRooms)));
    model.addAttribute(
      "devices",
      queryDevices(householdIds, guest, service.idsForSql(allowedDevices))
    );
    model.addAttribute("groups", queryGroups(householdIds));
    model.addAttribute("scenes", queryScenes(householdIds));
    return "groups";
  }

  @GetMapping("/automation")
  public String automationPage(Model model, HttpSession session) {
    if (!signed(session)) return "redirect:/login";
    populateCommon(model, session, "automation");
    long userId = userId(session);
    String householdIds = service.householdIdsForSql(userId);
    boolean guest = "GUEST".equals(session.getAttribute("role"));
    List<Long> allowedDevices = guest ? service.allowedGuestDevices(userId) : List.of();

    model.addAttribute("households", queryHouseholds(householdIds));
    model.addAttribute(
      "devices",
      queryDevices(householdIds, guest, service.idsForSql(allowedDevices))
    );
    model.addAttribute("groups", queryGroups(householdIds));
    model.addAttribute("scenes", queryScenes(householdIds));
    model.addAttribute(
      "rules",
      service.rows(
        "SELECT * FROM automation_rules WHERE household_id IN (" +
        householdIds +
        ") ORDER BY id DESC"
      )
    );
    model.addAttribute(
      "history",
      service.rows(
        "SELECT * FROM automation_history WHERE household_id IN (" +
        householdIds +
        ") ORDER BY id DESC LIMIT 20"
      )
    );
    return "automation";
  }

  @GetMapping("/monitoring")
  public String monitoringPage(Model model, HttpSession session) {
    if (!signed(session)) return "redirect:/login";
    populateCommon(model, session, "monitoring");
    long userId = userId(session);
    String householdIds = service.householdIdsForSql(userId);
    boolean guest = "GUEST".equals(session.getAttribute("role"));
    List<Long> allowedDevices = guest ? service.allowedGuestDevices(userId) : List.of();
    String guestDeviceIds = service.idsForSql(allowedDevices);

    model.addAttribute("households", queryHouseholds(householdIds));
    model.addAttribute("devices", queryDevices(householdIds, guest, guestDeviceIds));
    model.addAttribute(
      "readings",
      service.rows(
        "SELECT s.*, d.name device_name FROM sensor_readings s JOIN smart_devices d ON d.id=s.device_id " +
        "WHERE d.household_id IN (" + householdIds + ")" +
        (guest ? " AND d.id IN (" + guestDeviceIds + ")" : "") +
        " ORDER BY s.id DESC LIMIT 15"
      )
    );
    model.addAttribute("alerts", service.userAlerts(userId));
    model.addAttribute("subscriptions", service.userSubscriptions(userId));
    return "monitoring";
  }

  @GetMapping("/energy")
  public String energyPage(Model model, HttpSession session) {
    if (!signed(session)) return "redirect:/login";
    populateCommon(model, session, "energy");
    long userId = userId(session);
    String householdIds = service.householdIdsForSql(userId);
    boolean guest = "GUEST".equals(session.getAttribute("role"));
    List<Long> allowedDevices = guest ? service.allowedGuestDevices(userId) : List.of();

    model.addAttribute("households", queryHouseholds(householdIds));
    model.addAttribute("energy", service.dailyEnergyReports(userId));
    model.addAttribute(
      "devices",
      queryDevices(householdIds, guest, service.idsForSql(allowedDevices))
    );
    return "energy";
  }

  private String safeRedirect(String returnTo, String fallback) {
    if (returnTo != null && ALLOWED_PAGES.contains(returnTo)) {
      return "redirect:" + returnTo;
    }
    return "redirect:" + fallback;
  }

  private boolean owner(HttpSession s) {
    return "OWNER".equals(s.getAttribute("role"));
  }

  private boolean canManage(HttpSession s) {
    return signed(s) && (owner(s) || "MEMBER".equals(s.getAttribute("role")));
  }

  private long userId(HttpSession s) {
    return ((Number) s.getAttribute("userId")).longValue();
  }

  private boolean signed(HttpSession s) {
    return s.getAttribute("userId") != null;
  }

  @PostMapping("/households")
  public String household(
    @RequestParam String name,
    @RequestParam String address,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (owner(s)) {
      service.addHousehold(name, address, userId(s));
      ra.addFlashAttribute("flash", "Household \"" + name + "\" added.");
    }
    return "redirect:/households";
  }

  @PostMapping("/users")
  public String user(
    @RequestParam(defaultValue = "") String name,
    @RequestParam String email,
    @RequestParam(defaultValue = "") String password,
    @RequestParam String role,
    @RequestParam(required = false) List<Long> allowedDeviceIds,
    @RequestParam(required = false) List<Long> allowedRoomIds,
    @RequestParam(defaultValue = "0") long householdId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (owner(s) && service.canAccessHousehold(userId(s), householdId)) {
      service.registerWithPermissions(
        name,
        email,
        password,
        role,
        householdId,
        allowedDeviceIds,
        allowedRoomIds
      );
      ra.addFlashAttribute("flash", "User \"" + email + "\" (" + role + ") saved.");
    }
    return "redirect:/households";
  }

  @PostMapping("/rooms")
  public String room(
    @RequestParam String name,
    @RequestParam String floor,
    @RequestParam(defaultValue = "0") long householdId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s) && service.canAccessHousehold(userId(s), householdId)) {
      service.addRoom(name, floor, householdId, userId(s));
      ra.addFlashAttribute("flash", "Room \"" + name + "\" added.");
    }
    return "redirect:/devices";
  }

  @PostMapping("/devices")
  public String device(
    @RequestParam String name,
    @RequestParam String type,
    @RequestParam String vendor,
    @RequestParam(defaultValue = "0") long roomId,
    @RequestParam long householdId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s)) {
      long selectedHousehold = roomId == 0 ? householdId : service.householdForRoom(roomId);
      if (
        selectedHousehold == householdId &&
        service.canAccessHousehold(userId(s), selectedHousehold)
      ) {
        service.addDevice(name, type, vendor, roomId, selectedHousehold);
        ra.addFlashAttribute("flash", "Device \"" + name + "\" (" + vendor + ") added.");
      }
    }
    return "redirect:/devices";
  }

  @PostMapping("/devices/{id}/delete")
  public String deleteDevice(@PathVariable long id, HttpSession s, RedirectAttributes ra) {
    if (canManage(s) && service.canAccessDevice(userId(s), id)) {
      service.deleteDevice(id);
      ra.addFlashAttribute("flash", "Device removed.");
    }
    return "redirect:/devices";
  }

  @PostMapping("/devices/{id}/toggle")
  public String toggle(
    @PathVariable long id,
    @RequestParam(required = false) String returnTo,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canControlDevice(s, id)) {
      service.toggleDevice(id);
      ra.addFlashAttribute("flash", "Device power state toggled.");
    }
    return safeRedirect(returnTo, "/devices");
  }

  private boolean canControlDevice(HttpSession s, long id) {
    return (
      signed(s) &&
      service.canAccessDevice(userId(s), id) &&
      (canManage(s) ||
        ("GUEST".equals(s.getAttribute("role")) &&
          service.allowedGuestDevices(userId(s)).contains(id)))
    );
  }

  @PostMapping("/devices/{id}/temperature")
  public String temperature(
    @PathVariable long id,
    @RequestParam double temperature,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canControlDevice(s, id)) {
      service.setTemperature(id, temperature);
      ra.addFlashAttribute("flash", "Target temperature set to " + temperature + " °C.");
    }
    return "redirect:/devices";
  }

  @PostMapping("/devices/{id}/brightness")
  public String brightness(
    @PathVariable long id,
    @RequestParam int brightness,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canControlDevice(s, id)) {
      service.setBrightness(id, brightness);
      ra.addFlashAttribute("flash", "Brightness updated to " + brightness + "%.");
    }
    return "redirect:/devices";
  }

  @PostMapping("/devices/{id}/online")
  public String online(
    @PathVariable long id,
    @RequestParam boolean value,
    @RequestParam(defaultValue = "") String fault,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s) && service.canAccessDevice(userId(s), id)) {
      service.setDeviceOnline(id, value, fault);
      ra.addFlashAttribute("flash", "Device marked " + (value ? "ONLINE." : "OFFLINE."));
    }
    return "redirect:/devices";
  }

  @PostMapping("/rooms/{id}/on")
  public String roomOn(@PathVariable long id, HttpSession s, RedirectAttributes ra) {
    if (canManage(s) && service.canAccessRoom(userId(s), id)) {
      service.turnRoomOn(id);
      ra.addFlashAttribute("flash", "All online devices in the room turned ON.");
    }
    return "redirect:/devices";
  }

  @PostMapping("/groups")
  public String group(
    @RequestParam String name,
    @RequestParam(defaultValue = "0") long roomId,
    @RequestParam long householdId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s)) {
      long selectedHousehold = roomId == 0 ? householdId : service.householdForRoom(roomId);
      if (
        selectedHousehold == householdId &&
        service.canAccessHousehold(userId(s), selectedHousehold)
      ) {
        service.createGroup(name, roomId, selectedHousehold);
        ra.addFlashAttribute("flash", "Group \"" + name + "\" created.");
      }
    }
    return "redirect:/groups";
  }

  @PostMapping("/groups/add")
  public String groupAdd(
    @RequestParam long groupId,
    @RequestParam long deviceId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (
      canManage(s) &&
      service.canAccessGroup(userId(s), groupId) &&
      service.canAccessDevice(userId(s), deviceId)
    ) {
      service.addDeviceToGroup(groupId, deviceId);
      ra.addFlashAttribute("flash", "Device added to group.");
    }
    return "redirect:/groups";
  }

  @PostMapping("/groups/nest")
  public String groupNest(
    @RequestParam long parentGroupId,
    @RequestParam long childGroupId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (
      canManage(s) &&
      service.canAccessGroup(userId(s), parentGroupId) &&
      service.canAccessGroup(userId(s), childGroupId)
    ) {
      service.addGroupToGroup(parentGroupId, childGroupId);
      ra.addFlashAttribute("flash", "Nested child group under parent group.");
    }
    return "redirect:/groups";
  }

  @PostMapping("/groups/{id}/run")
  public String groupRun(
    @PathVariable long id,
    @RequestParam boolean on,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s) && service.canAccessGroup(userId(s), id)) {
      service.runGroup(id, on);
      ra.addFlashAttribute("flash", "Group switched " + (on ? "ON." : "OFF."));
    }
    return "redirect:/groups";
  }

  @PostMapping("/scenes")
  public String scene(
    @RequestParam String name,
    @RequestParam(defaultValue = "") String description,
    @RequestParam long householdId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s) && service.canAccessHousehold(userId(s), householdId)) {
      service.createScene(name, description, householdId);
      ra.addFlashAttribute("flash", "Scene \"" + name + "\" created.");
    }
    return "redirect:/groups";
  }

  @PostMapping("/scenes/add")
  public String sceneAdd(
    @RequestParam long sceneId,
    @RequestParam long deviceId,
    @RequestParam boolean on,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (
      canManage(s) &&
      service.canAccessScene(userId(s), sceneId) &&
      service.canAccessDevice(userId(s), deviceId)
    ) {
      service.addSceneDevice(sceneId, deviceId, on);
      ra.addFlashAttribute("flash", "Scene device action saved.");
    }
    return "redirect:/groups";
  }

  @PostMapping("/scenes/{id}/run")
  public String sceneRun(@PathVariable long id, HttpSession s, RedirectAttributes ra) {
    if (canManage(s) && service.canAccessScene(userId(s), id)) {
      service.runScene(id);
      ra.addFlashAttribute("flash", "Scene executed.");
    }
    return "redirect:/groups";
  }

  @PostMapping("/rules")
  public String rule(
    @RequestParam String name,
    @RequestParam String condition,
    @RequestParam String action,
    @RequestParam long householdId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s) && service.canAccessHousehold(userId(s), householdId)) {
      service.addRule(name, condition, action, householdId);
      ra.addFlashAttribute("flash", "Automation rule \"" + name + "\" added.");
    }
    return "redirect:/automation";
  }

  @PostMapping("/rules/{id}/enabled")
  public String ruleEnabled(
    @PathVariable long id,
    @RequestParam boolean enabled,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s) && service.canAccessRule(userId(s), id)) {
      service.setRuleEnabled(id, enabled);
      ra.addFlashAttribute("flash", "Rule " + (enabled ? "enabled." : "disabled."));
    }
    return "redirect:/automation";
  }

  @PostMapping("/rules/{id}/run")
  public String run(@PathVariable long id, HttpSession s, RedirectAttributes ra) {
    if (canManage(s) && service.canAccessRule(userId(s), id)) {
      service.runRule(id);
      ra.addFlashAttribute("flash", "Rule executed manually.");
    }
    return "redirect:/automation";
  }

  @PostMapping("/readings")
  public String reading(
    @RequestParam(defaultValue = "0") long deviceId,
    @RequestParam String type,
    @RequestParam double value,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (!signed(s)) return "redirect:/login";
    boolean guestReadingAllowed =
      !"GUEST".equals(s.getAttribute("role")) ||
      service.allowedGuestDevices(userId(s)).contains(deviceId);
    if (deviceId > 0 && guestReadingAllowed && service.canAccessDevice(userId(s), deviceId)) {
      service.addReading(deviceId, type, value);
      ra.addFlashAttribute("flash", "Sensor reading recorded (" + type + " = " + value + ").");
    }
    return "redirect:/monitoring";
  }

  @PostMapping("/subscriptions")
  public String subscription(
    @RequestParam String name,
    @RequestParam String type,
    @RequestParam double threshold,
    @RequestParam String comparison,
    @RequestParam String severity,
    @RequestParam long householdId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s) && service.canAccessHousehold(userId(s), householdId)) {
      service.addSubscription(name, type, threshold, comparison, severity, userId(s), householdId);
      ra.addFlashAttribute("flash", "Monitoring subscription \"" + name + "\" created.");
    }
    return "redirect:/monitoring";
  }

  @PostMapping("/alerts")
  public String alert(
    @RequestParam String message,
    @RequestParam String severity,
    @RequestParam long householdId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s) && service.canAccessHousehold(userId(s), householdId)) {
      service.addAlert(message, severity, null, householdId);
      ra.addFlashAttribute("flash", severity + " alert created.");
    }
    return "redirect:/monitoring";
  }

  @PostMapping("/alerts/{id}/ack")
  public String ack(
    @PathVariable long id,
    @RequestParam(required = false) String returnTo,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (signed(s)) {
      service.acknowledgeAlert(id, userId(s));
      ra.addFlashAttribute("flash", "Alert acknowledged.");
    }
    return safeRedirect(returnTo, "/monitoring");
  }

  @PostMapping("/energy")
  public String energy(
    @RequestParam String policy,
    @RequestParam long householdId,
    HttpSession s,
    RedirectAttributes ra
  ) {
    if (canManage(s) && service.canAccessHousehold(userId(s), householdId)) {
      service.setPolicyForUser(policy, userId(s), householdId);
      ra.addFlashAttribute("flash", "Energy policy \"" + policy + "\" applied.");
    }
    return "redirect:/energy";
  }

  @ExceptionHandler(Exception.class)
  public String error(Exception ex, Model model) {
    model.addAttribute(
      "message",
      "The request could not be completed. Please check your input and try again."
    );
    return "error";
  }
}
