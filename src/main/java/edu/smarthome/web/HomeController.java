package edu.smarthome.web;

import jakarta.servlet.http.HttpSession;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class HomeController {

  private final HomeService service;

  public HomeController(HomeService service) {
    this.service = service;
  }

  @GetMapping("/login")
  public String loginPage() {
    return "login";
  }

  @PostMapping("/login")
  public String login(
    @RequestParam String email,
    @RequestParam String password,
    HttpSession session,
    Model model
  ) {
    Map<String, Object> user = service.login(email, password);
    if (user == null) {
      model.addAttribute("error", "Email or password is incorrect");
      return "login";
    }
    session.setAttribute("userId", user.get("id"));
    session.setAttribute("userName", user.get("name"));
    session.setAttribute("role", user.get("role"));
    session.setAttribute("householdId", user.get("household_id"));
    return "redirect:/";
  }

  @PostMapping("/register")
  public String register(
    @RequestParam String name,
    @RequestParam String email,
    @RequestParam String password,
    @RequestParam(defaultValue = "0") long householdId
  ) {
    String role = service.count("app_users") == 0 ? "OWNER" : "GUEST";
    service.register(name, email, password, role, householdId);
    return "redirect:/login";
  }

  @GetMapping("/logout")
  public String logout(HttpSession s) {
    s.invalidate();
    return "redirect:/login";
  }

  @GetMapping("/")
  public String home(Model model, HttpSession session) {
    if (session.getAttribute("userId") == null) {
      return "redirect:/login";
    }
    model.addAttribute("userName", session.getAttribute("userName"));
    model.addAttribute("role", session.getAttribute("role"));
    long userId = userId(session);
    String householdIds = service.householdIdsForSql(userId);
    boolean guest = "GUEST".equals(session.getAttribute("role"));
    List<Long> allowedDevices = guest ? service.allowedGuestDevices(userId) : List.of();
    List<Long> allowedRooms = guest ? service.allowedGuestRooms(userId) : List.of();
    String guestRoomIds = service.idsForSql(allowedRooms);
    String guestDeviceIds = service.idsForSql(allowedDevices);

    Map<String, Object> stats = new HashMap<>(service.dashboard(userId));
    stats.put("activeAlerts", service.userActiveAlerts(userId));
    model.addAttribute("stats", stats);
    model.addAttribute("allowedGuestDevices", allowedDevices);
    model.addAttribute("allowedGuestRooms", allowedRooms);
    model.addAttribute("households", service.rows(
        "SELECT * FROM households WHERE id IN (" + householdIds + ") ORDER BY id DESC"));
    model.addAttribute("users", service.rows(
        "SELECT u.*, h.name household_name FROM app_users u LEFT JOIN households h ON h.id=u.household_id " +
        "WHERE u.household_id IN (" + householdIds + ") ORDER BY u.id DESC"));
    model.addAttribute("rooms", service.rows(
        "SELECT r.*, h.name household_name FROM rooms r LEFT JOIN households h ON h.id=r.household_id " +
        "WHERE r.household_id IN (" + householdIds + ")" +
        (guest ? " AND r.id IN (" + guestRoomIds + ")" : "") + " ORDER BY r.id DESC"));
    model.addAttribute("devices", service.rows(
        "SELECT d.*, r.name room_name, d.household_id FROM smart_devices d LEFT JOIN rooms r ON r.id=d.room_id " +
        "WHERE d.household_id IN (" + householdIds + ")" +
        (guest ? " AND d.id IN (" + guestDeviceIds + ")" : "") + " ORDER BY d.id DESC"));
    model.addAttribute("rules", service.rows(
        "SELECT * FROM automation_rules WHERE household_id IN (" + householdIds + ") ORDER BY id DESC"));
    model.addAttribute("readings", service.rows(
        "SELECT s.*, d.name device_name FROM sensor_readings s JOIN smart_devices d ON d.id=s.device_id " +
        "WHERE d.household_id IN (" + householdIds + ")" +
        (guest ? " AND d.id IN (" + guestDeviceIds + ")" : "") + " ORDER BY s.id DESC LIMIT 10"));
    model.addAttribute("alerts", service.userAlerts(userId));
    model.addAttribute("energy", service.dailyEnergyReports(userId));
    model.addAttribute("groups", service.rows(
        "SELECT g.*, r.name room_name FROM device_groups g LEFT JOIN rooms r ON r.id=g.room_id " +
        "WHERE g.household_id IN (" + householdIds + ") ORDER BY g.id DESC"));
    model.addAttribute("scenes", service.rows(
        "SELECT * FROM scenes WHERE household_id IN (" + householdIds + ") ORDER BY id DESC"));
    model.addAttribute("history", service.rows(
        "SELECT * FROM automation_history WHERE household_id IN (" + householdIds + ") ORDER BY id DESC LIMIT 10"));
    model.addAttribute(
      "subscriptions",
      service.userSubscriptions(userId)
    );
    return "index";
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
    HttpSession s
  ) {
    if (owner(s)) {
      service.addHousehold(name, address, userId(s));
    }
    return "redirect:/";
  }

  @PostMapping("/users")
  public String user(
    @RequestParam String name,
    @RequestParam String email,
    @RequestParam String password,
    @RequestParam String role,
    @RequestParam(required = false) List<Long> allowedDeviceIds,
    @RequestParam(required = false) List<Long> allowedRoomIds,
    @RequestParam(defaultValue = "0") long householdId,
    HttpSession s
  ) {
    if (owner(s) && service.canAccessHousehold(userId(s), householdId)) {
      service.registerWithPermissions(name, email, password, role, householdId, allowedDeviceIds, allowedRoomIds);
    }
    return "redirect:/";
  }

  @PostMapping("/rooms")
  public String room(
    @RequestParam String name,
    @RequestParam String floor,
    @RequestParam(defaultValue = "0") long householdId,
    HttpSession s
  ) {
    if (canManage(s) && service.canAccessHousehold(userId(s), householdId)) {
      service.addRoom(name, floor, householdId, userId(s));
    }
    return "redirect:/";
  }

  @PostMapping("/devices")
  public String device(
    @RequestParam String name,
    @RequestParam String type,
    @RequestParam String vendor,
    @RequestParam(defaultValue = "0") long roomId,
    HttpSession s
  ) {
    if (canManage(s)) {
      long householdId = roomId == 0 ? service.primaryHouseholdId(userId(s)) :
          service.householdForRoom(roomId);
      if (service.canAccessHousehold(userId(s), householdId))
        service.addDevice(name, type, vendor, roomId, householdId);
    }
    return "redirect:/";
  }

  @PostMapping("/devices/{id}/delete")
  public String deleteDevice(@PathVariable long id, HttpSession s) {
    if (canManage(s) && service.canAccessDevice(userId(s), id)) {
      service.deleteDevice(id);
    }
    return "redirect:/";
  }

  @PostMapping("/devices/{id}/toggle")
  public String toggle(@PathVariable long id, HttpSession s) {
    if (canControlDevice(s, id)) service.toggleDevice(id);
    return "redirect:/";
  }

  private boolean canControlDevice(HttpSession s, long id) {
    return signed(s) && service.canAccessDevice(userId(s), id) &&
        (canManage(s) || ("GUEST".equals(s.getAttribute("role")) &&
         service.allowedGuestDevices(userId(s)).contains(id)));
  }

  @PostMapping("/devices/{id}/temperature")
  public String temperature(@PathVariable long id, @RequestParam double temperature, HttpSession s) {
    if (canControlDevice(s, id)) service.setTemperature(id, temperature);
    return "redirect:/";
  }

  @PostMapping("/devices/{id}/brightness")
  public String brightness(@PathVariable long id, @RequestParam int brightness, HttpSession s) {
    if (canControlDevice(s, id)) service.setBrightness(id, brightness);
    return "redirect:/";
  }

  @PostMapping("/devices/{id}/online")
  public String online(
    @PathVariable long id,
    @RequestParam boolean value,
    @RequestParam(defaultValue = "") String fault,
    HttpSession s
  ) {
    if (canManage(s) && service.canAccessDevice(userId(s), id)) {
      service.setDeviceOnline(id, value, fault);
    }
    return "redirect:/";
  }

  @PostMapping("/rooms/{id}/on")
  public String roomOn(@PathVariable long id, HttpSession s) {
    if (canManage(s) && service.canAccessRoom(userId(s), id)) {
      service.turnRoomOn(id);
    }
    return "redirect:/";
  }

  @PostMapping("/groups")
  public String group(
    @RequestParam String name,
    @RequestParam(defaultValue = "0") long roomId,
    HttpSession s
  ) {
    if (canManage(s)) {
      long householdId = roomId == 0 ? service.primaryHouseholdId(userId(s)) : service.householdForRoom(roomId);
      if (service.canAccessHousehold(userId(s), householdId))
        service.createGroup(name, roomId, householdId);
    }
    return "redirect:/";
  }

  @PostMapping("/groups/add")
  public String groupAdd(
    @RequestParam long groupId,
    @RequestParam long deviceId,
    HttpSession s
  ) {
    if (canManage(s) && service.canAccessGroup(userId(s), groupId) &&
        service.canAccessDevice(userId(s), deviceId)) {
      service.addDeviceToGroup(groupId, deviceId);
    }
    return "redirect:/";
  }

  @PostMapping("/groups/nest")
  public String groupNest(
    @RequestParam long parentGroupId,
    @RequestParam long childGroupId,
    HttpSession s
  ) {
    if (canManage(s) && service.canAccessGroup(userId(s), parentGroupId) &&
        service.canAccessGroup(userId(s), childGroupId)) {
      service.addGroupToGroup(parentGroupId, childGroupId);
    }
    return "redirect:/";
  }

  @PostMapping("/groups/{id}/run")
  public String groupRun(
    @PathVariable long id,
    @RequestParam boolean on,
    HttpSession s
  ) {
    if (canManage(s) && service.canAccessGroup(userId(s), id)) {
      service.runGroup(id, on);
    }
    return "redirect:/";
  }

  @PostMapping("/scenes")
  public String scene(
    @RequestParam String name,
    @RequestParam(defaultValue = "") String description,
    HttpSession s
  ) {
    if (canManage(s)) {
      service.createScene(name, description, service.primaryHouseholdId(userId(s)));
    }
    return "redirect:/";
  }

  @PostMapping("/scenes/add")
  public String sceneAdd(
    @RequestParam long sceneId,
    @RequestParam long deviceId,
    @RequestParam boolean on,
    HttpSession s
  ) {
    if (canManage(s) && service.canAccessScene(userId(s), sceneId) &&
        service.canAccessDevice(userId(s), deviceId)) {
      service.addSceneDevice(sceneId, deviceId, on);
    }
    return "redirect:/";
  }

  @PostMapping("/scenes/{id}/run")
  public String sceneRun(@PathVariable long id, HttpSession s) {
    if (canManage(s) && service.canAccessScene(userId(s), id)) {
      service.runScene(id);
    }
    return "redirect:/";
  }

  @PostMapping("/rules")
  public String rule(
    @RequestParam String name,
    @RequestParam String condition,
    @RequestParam String action,
    HttpSession s
  ) {
    if (canManage(s)) {
      service.addRule(name, condition, action, service.primaryHouseholdId(userId(s)));
    }
    return "redirect:/";
  }

  @PostMapping("/rules/{id}/enabled")
  public String ruleEnabled(@PathVariable long id, @RequestParam boolean enabled, HttpSession s) {
    if (canManage(s) && service.canAccessRule(userId(s), id)) {
      service.setRuleEnabled(id, enabled);
    }
    return "redirect:/";
  }

  @PostMapping("/rules/{id}/run")
  public String run(@PathVariable long id, HttpSession s) {
    if (canManage(s) && service.canAccessRule(userId(s), id)) {
      service.runRule(id);
    }
    return "redirect:/";
  }

  @PostMapping("/readings")
  public String reading(
    @RequestParam(defaultValue = "0") long deviceId,
    @RequestParam String type,
    @RequestParam double value,
    HttpSession s
  ) {
    if (!signed(s)) return "redirect:/login";
    boolean guestReadingAllowed = !"GUEST".equals(s.getAttribute("role")) ||
        (deviceId > 0 && service.allowedGuestDevices(userId(s)).contains(deviceId));
    if (guestReadingAllowed &&
        (deviceId == 0 || service.canAccessDevice(userId(s), deviceId))) {
      service.addReading(deviceId, type, value);
    }
    return "redirect:/";
  }

  @PostMapping("/subscriptions")
  public String subscription(
    @RequestParam String name,
    @RequestParam String type,
    @RequestParam double threshold,
    @RequestParam String comparison,
    @RequestParam String severity,
    HttpSession s
  ) {
    if (canManage(s)) {
      service.addSubscription(name, type, threshold, comparison, severity,
          userId(s));
    }
    return "redirect:/";
  }

  @PostMapping("/alerts")
  public String alert(
    @RequestParam String message,
    @RequestParam String severity,
    HttpSession s
  ) {
    if (canManage(s)) {
      service.addAlert(message, severity, null, service.primaryHouseholdId(userId(s)));
    }
    return "redirect:/";
  }

  @PostMapping("/alerts/{id}/ack")
  public String ack(@PathVariable long id, HttpSession s) {
    if (signed(s)) {
      service.acknowledgeAlert(id, userId(s));
    }
    return "redirect:/";
  }

  @PostMapping("/energy")
  public String energy(@RequestParam String policy, HttpSession s) {
    if (canManage(s)) {
      service.setPolicyForUser(policy, userId(s));
    }
    return "redirect:/";
  }

  @ExceptionHandler(Exception.class)
  public String error(Exception ex, Model model) {
    model.addAttribute("message", ex.getMessage());
    return "error";
  }
}
