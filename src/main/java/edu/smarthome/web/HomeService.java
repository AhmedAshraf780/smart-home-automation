package edu.smarthome.web;

import edu.smarthome.patterns.abstractfactory.VendorFactories;
import edu.smarthome.patterns.chain.Alert;
import edu.smarthome.patterns.chain.CriticalHandler;
import edu.smarthome.patterns.chain.Handler;
import edu.smarthome.patterns.chain.InfoHandler;
import edu.smarthome.patterns.chain.WarningHandler;
import edu.smarthome.patterns.command.DevicePowerOnCommand;
import edu.smarthome.patterns.command.DevicePowerOffCommand;
import edu.smarthome.patterns.command.Invoker;
import edu.smarthome.patterns.common.SimulatedDevice;
import edu.smarthome.patterns.composite.DeviceLeaf;
import edu.smarthome.patterns.composite.RoomGroup;
import edu.smarthome.patterns.observer.EventSource;
import edu.smarthome.patterns.observer.Listener;
import edu.smarthome.patterns.strategy.EnergyContext;
import edu.smarthome.patterns.strategy.EnergyOperations;
import edu.smarthome.patterns.strategy.EnergyPolicies;
import edu.smarthome.patterns.strategy.EnergyPolicy;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HomeService {

  private final JdbcTemplate db;
  private final EventSource events = new EventSource();
  private final EventSource deviceEvents = new EventSource();
  private final ThreadLocal<Set<Long>> activeEventRules = ThreadLocal.withInitial(HashSet::new);
  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

  public HomeService(JdbcTemplate db) {
    this.db = db;
    deviceEvents.subscribe(this::evaluateDeviceEvent);
    events.subscribe((event, householdId) ->
        addAlert(event, "INFO", null, householdId));
  }

  public List<Long> accessibleHouseholds(long userId) {
    return db.queryForList(
        "SELECT id FROM households WHERE owner_id=? UNION " +
        "SELECT household_id FROM app_users WHERE id=? AND household_id IS NOT NULL ORDER BY id",
        Long.class, userId, userId);
  }

  public String householdIdsForSql(long userId) {
    return idsForSql(accessibleHouseholds(userId));
  }

  public long primaryHouseholdId(long userId) {
    List<Long> ids = accessibleHouseholds(userId);
    if (ids.isEmpty()) throw new IllegalStateException("Create or join a household first");
    return ids.get(0);
  }

  public boolean canAccessHousehold(long userId, long householdId) {
    return householdId > 0 && accessibleHouseholds(userId).contains(householdId);
  }

  public long householdForRoom(long roomId) {
    return db.queryForObject("SELECT household_id FROM rooms WHERE id=?", Long.class, roomId);
  }

  private boolean canAccessResource(String table, long resourceId, long userId) {
    Integer count = db.queryForObject(
        "SELECT COUNT(*) FROM " + table + " WHERE id=? AND household_id IN (" +
            householdIdsForSql(userId) + ")",
        Integer.class, resourceId);
    return count != null && count > 0;
  }

  public boolean canAccessRoom(long userId, long roomId) {
    return canAccessResource("rooms", roomId, userId);
  }

  public boolean canAccessDevice(long userId, long deviceId) {
    return canAccessResource("smart_devices", deviceId, userId);
  }

  public boolean canAccessGroup(long userId, long groupId) {
    return canAccessResource("device_groups", groupId, userId);
  }

  public boolean canAccessScene(long userId, long sceneId) {
    return canAccessResource("scenes", sceneId, userId);
  }

  public boolean canAccessRule(long userId, long ruleId) {
    return canAccessResource("automation_rules", ruleId, userId);
  }

  public List<Map<String, Object>> rows(String sql) {
    return db.queryForList(sql);
  }

  public int count(String table) {
    return db.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
  }

  public void register(
    String name,
    String email,
    String password,
    String role,
    long householdId
  ) {
    String hash = encoder.encode(password);
    db.update(
      "INSERT INTO app_users(name,email,password,role,household_id) VALUES (?,?,?,?,?)",
      name,
      email,
      hash,
      role,
      householdId == 0 ? null : householdId
    );
  }

  @Transactional
  public void registerWithPermissions(String name, String email, String password,
      String role, long householdId, List<Long> deviceIds) {
    registerWithPermissions(name, email, password, role, householdId, deviceIds, null);
  }

  @Transactional
  public void registerWithPermissions(String name, String email, String password,
      String role, long householdId, List<Long> deviceIds, List<Long> roomIds) {
    if (!List.of("OWNER", "MEMBER", "GUEST").contains(role))
      throw new IllegalArgumentException("Invalid household role");
    if (householdId <= 0) throw new IllegalArgumentException("Select a household");

    int existingUsers = db.queryForObject(
        "SELECT COUNT(*) FROM app_users WHERE lower(email)=lower(?)", Integer.class, email.trim());
    if (existingUsers > 0) {
      int assigned = db.update(
          "UPDATE app_users SET household_id=?, role=? " +
          "WHERE lower(email)=lower(?) AND role='GUEST' AND household_id IS NULL",
          householdId, role, email.trim());
      if (assigned != 1) {
        throw new IllegalArgumentException("This account is already assigned to a household or is not an unassigned guest");
      }
    } else {
      if (name == null || name.isBlank()) {
        throw new IllegalArgumentException("Name is required when creating a new account");
      }
      if (password == null || password.isBlank()) {
        throw new IllegalArgumentException("Password is required when creating a new account");
      }
      register(name, email, password, role, householdId);
    }
    if (!"GUEST".equals(role)) return;
    if (roomIds != null) {
      for (Long roomId : roomIds) {
        db.update("INSERT INTO guest_room_permissions(user_id,room_id) " +
            "SELECT u.id,r.id FROM app_users u JOIN rooms r ON r.id=? " +
            "WHERE lower(u.email)=lower(?) AND u.household_id=r.household_id ON CONFLICT DO NOTHING",
            roomId, email);
      }
    }
    if (deviceIds != null) {
      for (Long deviceId : deviceIds) {
        db.update("INSERT INTO guest_permissions(user_id,device_id) " +
            "SELECT u.id,d.id FROM app_users u JOIN smart_devices d ON d.id=? " +
            "WHERE lower(u.email)=lower(?) AND u.household_id=d.household_id ON CONFLICT DO NOTHING",
            deviceId, email);
      }
    }
  }

  public List<Long> allowedGuestRooms(long userId) {
    return db.queryForList("SELECT room_id FROM (" +
        "SELECT p.room_id FROM guest_room_permissions p JOIN app_users u ON u.id=p.user_id " +
        "JOIN rooms r ON r.id=p.room_id WHERE u.id=? AND u.role='GUEST' AND u.household_id=r.household_id " +
        "UNION SELECT d.room_id FROM guest_permissions p JOIN app_users u ON u.id=p.user_id " +
        "JOIN smart_devices d ON d.id=p.device_id WHERE u.id=? AND u.role='GUEST' " +
        "AND u.household_id=d.household_id AND d.room_id IS NOT NULL) allowed ORDER BY room_id",
        Long.class, userId, userId);
  }

  public String idsForSql(List<Long> ids) {
    if (ids == null || ids.isEmpty()) return "-1";
    return String.join(",", ids.stream().map(String::valueOf).toList());
  }

  public List<Long> allowedGuestDevices(long userId) {
    return db.queryForList("SELECT device_id FROM (" +
        "SELECT p.device_id FROM guest_permissions p JOIN app_users u ON u.id=p.user_id " +
        "JOIN smart_devices d ON d.id=p.device_id WHERE u.id=? AND u.role='GUEST' " +
        "AND u.household_id=d.household_id " +
        "UNION SELECT d.id FROM guest_room_permissions p JOIN app_users u ON u.id=p.user_id " +
        "JOIN rooms r ON r.id=p.room_id JOIN smart_devices d ON d.room_id=r.id " +
        "WHERE u.id=? AND u.role='GUEST' AND u.household_id=r.household_id " +
        "AND d.household_id=u.household_id) permitted ORDER BY device_id",
        Long.class, userId, userId);
  }

  public Map<String, Object> login(String email, String password) {
    List<Map<String, Object>> found = db.queryForList(
      "SELECT * FROM app_users WHERE lower(email)=lower(?)",
      email
    );
    if (found.isEmpty()) return null;
    Map<String, Object> user = found.get(0);
    String saved = (String) user.get("password");
    boolean valid = saved.startsWith("$2")
      ? encoder.matches(password, saved)
      : saved.equals(password);
    if (!valid) return null;
    if (!saved.startsWith("$2")) {
      db.update(
        "UPDATE app_users SET password=? WHERE id=?",
        encoder.encode(password),
        user.get("id")
      );
    }
    return user;
  }

  public void addHousehold(String n, String a) {
    db.update("INSERT INTO households(name,address) VALUES (?,?)", n, a);
  }

  public void addHousehold(String n, String a, long ownerId) {
    Long householdId = db.queryForObject(
        "INSERT INTO households(name,address,owner_id) VALUES (?,?,?) RETURNING id",
        Long.class, n, a, ownerId);
    db.update("UPDATE app_users SET household_id=? WHERE id=? AND household_id IS NULL",
        householdId, ownerId);
  }

  public void addRoom(String n, String f, long h) {
    db.update(
      "INSERT INTO rooms(name,floor_name,household_id) VALUES (?,?,?)",
      n, f, h == 0 ? null : h
    );
  }

  public void addRoom(String n, String f, long h, long userId) {
    if (!canAccessHousehold(userId, h))
      throw new IllegalArgumentException("You cannot add a room to this household");
    addRoom(n, f, h);
  }

  public void addDevice(String n, String type, String vendor, long room) {
    long householdId = room == 0 ? 0 : db.queryForObject(
        "SELECT household_id FROM rooms WHERE id=?", Long.class, room);
    addDevice(n, type, vendor, room, householdId);
  }

  public void addDevice(String n, String type, String vendor, long room, long householdId) {
    String t = type.toUpperCase();
    if (!List.of("LIGHT", "THERMOSTAT", "PLUG", "SENSOR").contains(t)) {
      throw new IllegalArgumentException("Unsupported device type");
    }
    SimulatedDevice d = VendorFactories.forVendor(vendor).create(n, t);
    double watts = switch (t) {
      case "LIGHT" -> 10;
      case "THERMOSTAT" -> 80;
      case "PLUG" -> 50;
      default -> 0;
    };
    if (householdId <= 0) throw new IllegalArgumentException("Select a household");
    if (room > 0) {
      Integer validRoom = db.queryForObject(
          "SELECT COUNT(*) FROM rooms WHERE id=? AND household_id=?", Integer.class, room, householdId);
      if (validRoom == null || validRoom == 0)
        throw new IllegalArgumentException("Room does not belong to this household");
    }
    db.update(
      "INSERT INTO smart_devices(name,type,vendor,room_id,power_watts,household_id) VALUES (?,?,?,?,?,?)",
      d.name(), t, d.vendor(), room == 0 ? null : room, watts, householdId
    );
  }

  @Transactional
  public void deleteDevice(long id) {
    String deviceId = String.valueOf(id);
    db.update("UPDATE automation_rules SET enabled=false WHERE condition_text IN (?, ?, ?, ?)",
        "DEVICE_ON=" + deviceId, "DEVICE_OFF=" + deviceId,
        "DEVICE_ONLINE=" + deviceId, "DEVICE_OFFLINE=" + deviceId);
    db.update("DELETE FROM sensor_readings WHERE device_id=?", id);
    db.update("DELETE FROM smart_devices WHERE id=?", id);
  }

  private SimulatedDevice vendorDevice(Map<String, Object> row) {
    return VendorFactories.forVendor((String) row.get("vendor"))
        .create((String) row.get("name"), (String) row.get("type"));
  }

  public void setTemperature(long id, double temperature) {
    if (!Double.isFinite(temperature) || temperature < 16 || temperature > 30)
      throw new IllegalArgumentException("Temperature must be between 16 and 30");
    SimulatedDevice device = vendorDevice(db.queryForMap("SELECT * FROM smart_devices WHERE id=? AND type='THERMOSTAT' AND is_online=true", id));
    device.setTemperature(temperature);
    int updated = db.update(
        "UPDATE smart_devices SET temperature=? WHERE id=? AND type='THERMOSTAT' AND is_online=true",
        device.temperature(), id);
    if (updated == 0) throw new IllegalStateException("Thermostat unavailable");
    Map<String, Object> row = db.queryForMap("SELECT * FROM smart_devices WHERE id=?", id);
    events.publish("Device " + id + " temperature set to " + temperature,
        ((Number) row.get("household_id")).longValue());
  }

  public void setBrightness(long id, int brightness) {
    if (brightness < 0 || brightness > 100)
      throw new IllegalArgumentException("Brightness must be between 0 and 100");
    SimulatedDevice device = vendorDevice(db.queryForMap("SELECT * FROM smart_devices WHERE id=? AND type='LIGHT' AND is_online=true", id));
    device.setBrightness(brightness);
    int updated = db.update(
        "UPDATE smart_devices SET brightness=? WHERE id=? AND type='LIGHT' AND is_online=true",
        device.brightness(), id);
    if (updated == 0) throw new IllegalStateException("Light unavailable");
    Map<String, Object> row = db.queryForMap("SELECT * FROM smart_devices WHERE id=?", id);
    events.publish("Device " + id + " brightness set to " + brightness,
        ((Number) row.get("household_id")).longValue());
  }

  public void toggleDevice(long id) {
    Map<String, Object> d = db.queryForMap(
      "SELECT * FROM smart_devices WHERE id=?",
      id
    );
    if (!((Boolean) d.get("is_online"))) throw new IllegalStateException(
      "Device is offline"
    );
    boolean on = (Boolean) d.get("is_on");
    changePower(id, !on);
    events.publish(d.get("name") + (on ? " turned OFF" : " turned ON"),
        ((Number) d.get("household_id")).longValue());
  }

  public void setDeviceOnline(long id, boolean online, String fault) {
    Map<String, Object> device = db.queryForMap(
        "SELECT household_id, is_online FROM smart_devices WHERE id=?", id);
    Object householdValue = device.get("household_id");
    Long householdId = householdValue == null ? null : ((Number) householdValue).longValue();
    boolean previous = Boolean.TRUE.equals(device.get("is_online"));

    String faultMessage = null;
    if (!online) {
      faultMessage = fault == null || fault.isBlank() ? "Device unavailable" : fault;
    }
    db.update(
      "UPDATE smart_devices SET is_online=?,fault_message=? WHERE id=?",
      online, faultMessage, id
    );
    if (!online) addAlert("Device " + id + " is offline: " + fault, "WARNING", null, householdId);
    else events.publish("Device " + id + " is back online", householdId);
    if (previous != online) deviceEvents.publish(
        (online ? "DEVICE_ONLINE=" : "DEVICE_OFFLINE=") + id, householdId);
  }

  public void turnRoomOn(long roomId) {
    List<Long> changedIds = new ArrayList<>();
    RoomGroup group = new RoomGroup();
    for (Map<String, Object> d : db.queryForList(
      "SELECT * FROM smart_devices WHERE room_id=? AND is_online=true",
      roomId
    )) {
      long id = ((Number) d.get("id")).longValue();
      SimulatedDevice device = vendorDevice(d);
      group.add(new DeviceLeaf(device));
      if (!Boolean.TRUE.equals(d.get("is_on"))) changedIds.add(id);
    }
    group.turnOn();
    db.update(
      "UPDATE smart_devices SET is_on=true WHERE room_id=? AND is_online=true",
      roomId
    );
    Long householdId = db.queryForObject("SELECT household_id FROM rooms WHERE id=?", Long.class, roomId);
    events.publish("Room " + roomId + " devices turned ON", householdId);
    for (Long id : changedIds) deviceEvents.publish("DEVICE_ON=" + id, householdId);
  }

  public void createGroup(String name, long roomId) {
    db.update("INSERT INTO device_groups(name,room_id) VALUES (?,?)",
        name, roomId == 0 ? null : roomId);
  }

  public void createGroup(String name, long roomId, long householdId) {
    if (householdId <= 0) throw new IllegalArgumentException("Select a household");
    if (roomId > 0) {
      Integer valid = db.queryForObject("SELECT COUNT(*) FROM rooms WHERE id=? AND household_id=?",
          Integer.class, roomId, householdId);
      if (valid == null || valid == 0) throw new IllegalArgumentException("Room does not belong to this household");
    }
    db.update("INSERT INTO device_groups(name,room_id,household_id) VALUES (?,?,?)",
        name, roomId == 0 ? null : roomId, householdId);
  }

  public void addDeviceToGroup(long groupId, long deviceId) {
    Integer valid = db.queryForObject(
        "SELECT COUNT(*) FROM device_groups g JOIN smart_devices d ON d.id=? " +
        "WHERE g.id=? AND g.household_id=d.household_id", Integer.class, deviceId, groupId);
    if (valid == null || valid == 0) throw new IllegalArgumentException("Group and device must belong to the same household");
    db.update("INSERT INTO group_devices(group_id,device_id) VALUES (?,?) ON CONFLICT DO NOTHING",
        groupId, deviceId);
  }

  public void addGroupToGroup(long parent, long child) {
    if (parent == child) throw new IllegalArgumentException("A group cannot contain itself");
    Integer sameHousehold = db.queryForObject(
        "SELECT COUNT(*) FROM device_groups p JOIN device_groups c ON c.id=? " +
        "WHERE p.id=? AND p.household_id IS NOT DISTINCT FROM c.household_id", Integer.class, child, parent);
    if (sameHousehold == null || sameHousehold == 0)
      throw new IllegalArgumentException("Nested groups must belong to the same household");
    Integer cycle = db.queryForObject(
      "WITH RECURSIVE descendants(id) AS (" +
        "SELECT child_group_id FROM group_groups WHERE parent_group_id=? " +
        "UNION SELECT gg.child_group_id FROM group_groups gg JOIN descendants d ON gg.parent_group_id=d.id" +
        ") SELECT COUNT(*) FROM descendants WHERE id=?",
      Integer.class,
      child,
      parent
    );
    if (cycle > 0) throw new IllegalArgumentException(
      "This would create a group cycle"
    );
    db.update(
      "INSERT INTO group_groups(parent_group_id,child_group_id) VALUES (?,?) ON CONFLICT DO NOTHING",
      parent,
      child
    );
  }

  public void runGroup(long id, boolean on) {
    Long householdId = db.queryForObject(
        "SELECT household_id FROM device_groups WHERE id=?", Long.class, id);
    List<Long> changedIds = new ArrayList<>();
    RoomGroup group = buildGroup(id, householdId, on,
        new HashSet<>(), new HashSet<>(), changedIds);

    if (on) group.turnOn();
    else group.turnOff();

    for (Long deviceId : changedIds) {
      int changed = db.update(
          "UPDATE smart_devices SET is_on=? WHERE id=? AND is_online=true AND is_on<>?",
          on, deviceId, on);
      if (changed > 0) {
        deviceEvents.publish((on ? "DEVICE_ON=" : "DEVICE_OFF=") + deviceId, householdId);
      }
    }
    events.publish("Group " + id + " switched " + (on ? "ON" : "OFF"), householdId);
  }

  private RoomGroup buildGroup(long groupId, long householdId, boolean on,
      Set<Long> visitedGroups, Set<Long> visitedDevices, List<Long> changedIds) {
    RoomGroup group = new RoomGroup();
    if (!visitedGroups.add(groupId)) return group;

    List<Map<String, Object>> devices = db.queryForList(
        "SELECT d.* FROM smart_devices d JOIN group_devices gd ON d.id=gd.device_id " +
        "WHERE gd.group_id=? AND d.household_id=? AND d.is_online=true ORDER BY d.id",
        groupId, householdId);
    for (Map<String, Object> deviceRow : devices) {
      long deviceId = ((Number) deviceRow.get("id")).longValue();
      if (!visitedDevices.add(deviceId)) continue;
      group.add(new DeviceLeaf(vendorDevice(deviceRow)));
      if (!Boolean.valueOf(on).equals(deviceRow.get("is_on"))) changedIds.add(deviceId);
    }

    List<Long> childGroups = db.queryForList(
        "SELECT gg.child_group_id FROM group_groups gg " +
        "JOIN device_groups child ON child.id=gg.child_group_id " +
        "WHERE gg.parent_group_id=? AND child.household_id=? ORDER BY gg.child_group_id",
        Long.class, groupId, householdId);
    for (Long childGroupId : childGroups) {
      group.add(buildGroup(childGroupId, householdId, on,
          visitedGroups, visitedDevices, changedIds));
    }
    return group;
  }

  public void createScene(String name, String description) {
    Long householdId = db.queryForObject("SELECT id FROM households ORDER BY id DESC LIMIT 1", Long.class);
    db.update("INSERT INTO scenes(name,description,household_id) VALUES (?,?,?)",
        name, description, householdId);
  }

  public void createScene(String name, String description, long householdId) {
    if (householdId <= 0) throw new IllegalArgumentException("Select a household");
    db.update("INSERT INTO scenes(name,description,household_id) VALUES (?,?,?)",
        name, description, householdId);
  }

  public void addSceneDevice(long scene, long device, boolean on) {
    Integer valid = db.queryForObject(
        "SELECT COUNT(*) FROM scenes s JOIN smart_devices d ON d.id=? " +
        "WHERE s.id=? AND s.household_id=d.household_id", Integer.class, device, scene);
    if (valid == null || valid == 0) throw new IllegalArgumentException("Scene and device must belong to the same household");
    db.update("INSERT INTO scene_devices(scene_id,device_id,turn_on) VALUES (?,?,?) " +
        "ON CONFLICT(scene_id,device_id) DO UPDATE SET turn_on=EXCLUDED.turn_on", scene, device, on);
  }

  public void runScene(long id) {
    Long householdId = db.queryForObject("SELECT household_id FROM scenes WHERE id=?", Long.class, id);
    for (Map<String, Object> row : db.queryForList(
        "SELECT sd.device_id,sd.turn_on FROM scene_devices sd JOIN smart_devices d ON d.id=sd.device_id " +
        "WHERE sd.scene_id=? AND d.household_id=? ORDER BY sd.device_id", id, householdId)) {
      changePower(((Number) row.get("device_id")).longValue(), Boolean.TRUE.equals(row.get("turn_on")));
    }
    events.publish("Scene " + id + " executed", householdId);
  }

  private void evaluateDeviceEvent(String condition, Long householdId) {
    if (householdId == null) return;
    Set<Long> active = activeEventRules.get();
    boolean root = active.isEmpty();
    try {
      for (Map<String, Object> rule : db.queryForList(
          "SELECT * FROM automation_rules WHERE enabled=true AND condition_text=? " +
          "AND household_id=? ORDER BY id",
          condition, householdId)) {
        long id = ((Number) rule.get("id")).longValue();
        if (!active.add(id)) continue;
        try {
          Long ruleHouseholdId = ((Number) rule.get("household_id")).longValue();
          executeAction((String) rule.get("action_text"), ruleHouseholdId);
          db.update("INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
              id, rule.get("name"), "SUCCESS", "Device event: " + condition, ruleHouseholdId);
        } catch (Exception ex) {
          String message = String.valueOf(ex.getMessage());
          db.update("INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
              id, rule.get("name"), "FAILED", message.substring(0, Math.min(250, message.length())),
              rule.get("household_id"));
        }
      }
    } finally {
      if (root) activeEventRules.remove();
    }
  }

  private void changePower(long id, boolean on) {
    Map<String, Object> row = db.queryForMap("SELECT * FROM smart_devices WHERE id=?", id);
    if (!Boolean.TRUE.equals(row.get("is_online")) || Boolean.valueOf(on).equals(row.get("is_on"))) return;
    SimulatedDevice device = vendorDevice(row);
    Invoker invoker = new Invoker();
    if (on) {
      invoker.setCommand(new DevicePowerOnCommand(device));
    } else {
      invoker.setCommand(new DevicePowerOffCommand(device));
    }
    invoker.executeCommand();
    int changed = db.update("UPDATE smart_devices SET is_on=? WHERE id=? AND is_online=true AND is_on<>?",
        device.isOn(), id, on);
    if (changed > 0) {
      Object householdValue = row.get("household_id");
      Long householdId = householdValue == null ? null : ((Number) householdValue).longValue();
      deviceEvents.publish((on ? "DEVICE_ON=" : "DEVICE_OFF=") + id, householdId);
    }
  }

  private void changeAllPower(boolean on, Long householdId) {
    String scope = householdId == null ? "" : " AND household_id=" + householdId;
    for (Long id : db.queryForList("SELECT id FROM smart_devices WHERE is_online=true" + scope +
        (on ? " AND type<>'SENSOR'" : "") + " ORDER BY id", Long.class)) {
      changePower(id, on);
    }
  }

  public void addRule(String n, String condition, String action) {
    Long householdId = db.queryForObject("SELECT id FROM households ORDER BY id DESC LIMIT 1", Long.class);
    addRule(n, condition, action, householdId == null ? 0 : householdId);
  }

  public void addRule(String n, String condition, String action, long householdId) {
    String c = condition.trim().toUpperCase(Locale.ROOT);
    if (c.startsWith("DEVICE_")) {
      if (!c.matches("DEVICE_(ON|OFF|ONLINE|OFFLINE)=[1-9][0-9]*"))
        throw new IllegalArgumentException("Invalid device event");
      long id = Long.parseLong(c.substring(c.indexOf('=') + 1));
      Integer count = db.queryForObject("SELECT COUNT(*) FROM smart_devices WHERE id=? AND household_id=?",
          Integer.class, id, householdId);
      if (count == 0) throw new IllegalArgumentException("Device not found in this household");
    }
    if (householdId <= 0) throw new IllegalArgumentException("Select a household");
    validateActionHousehold(action, householdId);
    db.update("INSERT INTO automation_rules(name,condition_text,action_text,household_id) VALUES (?,?,?,?)",
        n, c, action, householdId);
  }

  private void validateActionHousehold(String action, long householdId) {
    if (action.startsWith("SCENE:")) {
      long id = Long.parseLong(action.substring(6));
      Integer count = db.queryForObject("SELECT COUNT(*) FROM scenes WHERE id=? AND household_id=?",
          Integer.class, id, householdId);
      if (count == null || count == 0) throw new IllegalArgumentException("Scene belongs to another household");
    } else if (action.startsWith("GROUP_ON:") || action.startsWith("GROUP_OFF:")) {
      long id = Long.parseLong(action.substring(action.indexOf(':') + 1));
      Integer count = db.queryForObject("SELECT COUNT(*) FROM device_groups WHERE id=? AND household_id=?",
          Integer.class, id, householdId);
      if (count == null || count == 0) throw new IllegalArgumentException("Group belongs to another household");
    } else if (!List.of("TURN_ON_ALL", "TURN_OFF_ALL").contains(action)) {
      throw new IllegalArgumentException("Unsupported automation action");
    }
  }

  public void setRuleEnabled(long id, boolean enabled) {
    db.update("UPDATE automation_rules SET enabled=? WHERE id=?", enabled, id);
  }

  public void runRule(long id) {
    Map<String, Object> rule = db.queryForMap(
      "SELECT * FROM automation_rules WHERE id=?",
      id
    );
    if (!((Boolean) rule.get("enabled"))) return;
    long householdId = ((Number) rule.get("household_id")).longValue();
    try {
      executeAction((String) rule.get("action_text"), householdId);
      db.update(
        "INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
        id, rule.get("name"), "SUCCESS", "Manually executed", householdId
      );
    } catch (RuntimeException ex) {
      recordRuleFailure(rule, "Manual execution failed: " + errorMessage(ex));
      throw ex;
    }
  }

  private String errorMessage(Exception ex) {
    String message = ex.getMessage();
    return message == null || message.isBlank() ? ex.getClass().getSimpleName() : message;
  }

  private void recordRuleFailure(Map<String, Object> rule, String details) {
    String message = details == null ? "Automation failed" : details;
    db.update(
      "INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
      rule.get("id"), rule.get("name"), "FAILED",
      message.substring(0, Math.min(250, message.length())), rule.get("household_id")
    );
  }

  private boolean hasRuleHistoryThisMinute(Object ruleId) {
    Integer count = db.queryForObject(
      "SELECT COUNT(*) FROM automation_history WHERE rule_id=? AND executed_at>=date_trunc('minute',CURRENT_TIMESTAMP)",
      Integer.class, ruleId
    );
    return count != null && count > 0;
  }

  private void executeAction(String action, Long householdId) {
    if ("TURN_ON_ALL".equals(action)) {
      changeAllPower(true, householdId);
    } else if ("TURN_OFF_ALL".equals(action)) {
      changeAllPower(false, householdId);
    } else if (action.startsWith("SCENE:")) {
      runScene(Long.parseLong(action.substring(6)));
    } else if (action.startsWith("GROUP_ON:")) {
      runGroup(Long.parseLong(action.substring(9)), true);
    } else if (action.startsWith("GROUP_OFF:")) {
      runGroup(Long.parseLong(action.substring(10)), false);
    } else {
      throw new IllegalArgumentException("Unsupported automation action");
    }
  }

  @Scheduled(fixedDelay = 30000)
  public void evaluateRules() {
    escalateOldAlerts();
    List<Map<String, Object>> rules = db.queryForList(
      "SELECT * FROM automation_rules WHERE enabled=true"
    );
    LocalTime now = LocalTime.now().truncatedTo(ChronoUnit.MINUTES);
    for (Map<String, Object> rule : rules) {
      String c = ((String) rule.get("condition_text")).trim().toUpperCase();
      boolean match = false;
      try {
        if (c.equals("ALWAYS")) {
          match = true;
        } else if (c.startsWith("TIME=")) {
          match = now.equals(LocalTime.parse(c.substring(5)));
        } else if (c.startsWith("TEMP_GT=") || c.startsWith("TEMP_LT=")) {
          boolean greater = c.startsWith("TEMP_GT=");
          double threshold = Double.parseDouble(c.substring(8));
          List<Double> readings = db.queryForList(
            "SELECT sr.reading_value FROM sensor_readings sr " +
              "JOIN smart_devices d ON d.id=sr.device_id " +
              "WHERE upper(sr.reading_type)='TEMPERATURE' AND d.household_id=? " +
              "ORDER BY sr.recorded_at DESC LIMIT 1",
            Double.class,
            rule.get("household_id")
          );
          if (!readings.isEmpty()) {
            double value = readings.get(0);
            match = greater ? value > threshold : value < threshold;
          }
        }
      } catch (RuntimeException ex) {
        if (!hasRuleHistoryThisMinute(rule.get("id"))) {
          recordRuleFailure(rule, "Condition evaluation failed (" + c + "): " + errorMessage(ex));
        }
        continue;
      }

      if (match && !hasRuleHistoryThisMinute(rule.get("id"))) {
        try {
          Long householdId = rule.get("household_id") == null ? null : ((Number) rule.get("household_id")).longValue();
          executeAction((String) rule.get("action_text"), householdId);
          db.update(
            "INSERT INTO automation_history(rule_id,rule_name,result,details,household_id) VALUES (?,?,?,?,?)",
            rule.get("id"), rule.get("name"), "SUCCESS", "Automatic condition: " + c, householdId
          );
        } catch (RuntimeException ex) {
          recordRuleFailure(rule, "Automatic execution failed: " + errorMessage(ex));
        }
      }
    }
  }

  public void addReading(long device, String type, double value) {
    String readingType = type.toUpperCase(Locale.ROOT);
    if (!Double.isFinite(value)) throw new IllegalArgumentException("Reading value must be finite");
    if (device <= 0) throw new IllegalArgumentException("Select a sensor device");
    if (!List.of("TEMPERATURE", "MOTION", "POWER").contains(readingType))
      throw new IllegalArgumentException("Unsupported sensor reading type");
    Map<String, Object> sensor = db.queryForMap(
        "SELECT type, household_id FROM smart_devices WHERE id=?", device);
    if (!"SENSOR".equalsIgnoreCase((String) sensor.get("type")))
      throw new IllegalArgumentException("Readings can only be recorded for SENSOR devices");
    Long householdId = ((Number) sensor.get("household_id")).longValue();
    db.update(
      "INSERT INTO sensor_readings(device_id,reading_type,reading_value) VALUES (?,?,?)",
      device, readingType, value
    );
    List<Map<String, Object>> subs = db.queryForList(
      "SELECT * FROM monitoring_subscriptions WHERE enabled=true AND household_id=? " +
        "AND user_id IS NOT NULL AND upper(reading_type)=? ORDER BY id",
      householdId,
      readingType
    );
    for (Map<String, Object> s : subs) {
      double threshold = ((Number) s.get("threshold")).doubleValue();
      String cmp = (String) s.get("comparison");
      if (
        ("GT".equals(cmp) && value > threshold) ||
        ("LT".equals(cmp) && value < threshold)
      ) {
        addAlert(
          "Monitor " +
            s.get("name") +
            ": " +
            type +
            " = " +
            value +
            " (threshold " +
            cmp +
            " " +
            threshold +
            ")",
          (String) s.get("severity"),
          s.get("user_id") == null ? null : ((Number) s.get("user_id")).longValue(),
          householdId
        );
      }
    }
    if ("TEMPERATURE".equalsIgnoreCase(type) && value > 35) {
      addAlert("High temperature reading: " + value, "WARNING", null, householdId);
    }
  }

  public void addSubscription(String name, String type, double threshold,
      String comparison, String severity, long userId, long householdId) {
    if (!canAccessHousehold(userId, householdId))
      throw new IllegalArgumentException("You cannot subscribe in this household");
    if (!List.of("TEMPERATURE", "MOTION", "POWER").contains(type.toUpperCase(Locale.ROOT)))
      throw new IllegalArgumentException("Unsupported monitoring type");
    if (!List.of("GT", "LT").contains(comparison.toUpperCase(Locale.ROOT)))
      throw new IllegalArgumentException("Unsupported comparison");
    if (!List.of("WARNING", "CRITICAL").contains(severity.toUpperCase(Locale.ROOT)))
      throw new IllegalArgumentException("Unsupported alert severity");
    if (!Double.isFinite(threshold)) throw new IllegalArgumentException("Threshold must be finite");
    db.update(
      "INSERT INTO monitoring_subscriptions(name,reading_type,threshold,comparison,severity,user_id,household_id) VALUES (?,?,?,?,?,?,?)",
      name, type.toUpperCase(Locale.ROOT), threshold, comparison.toUpperCase(Locale.ROOT),
      severity.toUpperCase(Locale.ROOT), userId, householdId
    );
  }

  public List<Map<String, Object>> userSubscriptions(long userId) {
    return db.queryForList("SELECT * FROM monitoring_subscriptions WHERE user_id=? ORDER BY id DESC", userId);
  }

  public List<Map<String, Object>> userAlerts(long userId) {
    return userAlerts(userId, householdIdsForSql(userId));
  }

  public List<Map<String, Object>> userAlerts(long userId, String householdIds) {
    return db.queryForList("SELECT * FROM alerts WHERE " +
        "(household_id IN (" + householdIds + ") AND user_id IS NULL OR user_id=?) " +
        "ORDER BY CASE severity WHEN 'CRITICAL' THEN 0 WHEN 'WARNING' THEN 1 ELSE 2 END, id DESC LIMIT 10",
        userId);
  }

  public int userActiveAlerts(long userId) {
    return db.queryForObject("SELECT COUNT(*) FROM alerts WHERE status='NEW' AND " +
        "(household_id IN (" + householdIdsForSql(userId) + ") AND user_id IS NULL OR user_id=?)",
        Integer.class, userId);
  }

  public void addAlert(String message, String severity) {
    throw new IllegalArgumentException("An alert must belong to a household");
  }

  public void addAlert(String message, String severity, Long userId) {
    Long householdId = null;
    if (userId != null) {
      List<Long> ids = db.queryForList(
          "SELECT household_id FROM app_users WHERE id=? AND household_id IS NOT NULL",
          Long.class, userId);
      if (!ids.isEmpty()) householdId = ids.get(0);
    }
    if (householdId == null) throw new IllegalArgumentException("An alert must belong to a household");
    addAlert(message, severity, userId, householdId);
  }

  public void addAlert(String message, String severity, Long userId, Long householdId) {
    if (householdId == null || householdId <= 0)
      throw new IllegalArgumentException("An alert must belong to a household");
    String level = severity.toUpperCase(Locale.ROOT);
    if (!List.of("INFO", "WARNING", "CRITICAL").contains(level))
      throw new IllegalArgumentException("Invalid alert severity");
    Handler chain = new CriticalHandler(a -> {
      saveAlert(a, userId, householdId);
      notifyHouseholdOwners(a, userId, householdId);
    });
    Handler warning = new WarningHandler(a -> saveAlert(a, userId, householdId));
    chain.setNextHandler(warning);
    warning.setNextHandler(new InfoHandler(a -> saveAlert(a, null, householdId)));
    chain.handle(new Alert(message, level));
  }

  private void saveAlert(Alert alert, Long userId, Long householdId) {
    db.update("INSERT INTO alerts(message,severity,user_id,household_id) VALUES (?,?,?,?)",
        alert.getMessage(), alert.getSeverity(), userId, householdId);
  }

  private void notifyHouseholdOwners(Alert alert, Long userId, Long householdId) {
    if (householdId == null && userId != null) {
      List<Long> ids = db.queryForList("SELECT household_id FROM app_users WHERE id=? AND household_id IS NOT NULL",
          Long.class, userId);
      if (!ids.isEmpty()) householdId = ids.get(0);
    }
    if (householdId == null) return;
    for (Long ownerId : db.queryForList(
        "SELECT id FROM app_users WHERE role='OWNER' AND household_id=? AND id<>? " +
        "UNION SELECT owner_id FROM households WHERE id=? AND owner_id IS NOT NULL AND owner_id<>?",
        Long.class, householdId, userId == null ? -1L : userId,
        householdId, userId == null ? -1L : userId)) {
      saveAlert(alert, ownerId, householdId);
    }
  }

  public void acknowledgeAlert(long id, long userId) {
    db.update("UPDATE alerts SET status='ACKNOWLEDGED' WHERE id=? AND (" +
        "user_id=? OR (user_id IS NULL AND household_id IN (" +
        "SELECT id FROM households WHERE owner_id=? UNION " +
        "SELECT household_id FROM app_users WHERE id=? AND household_id IS NOT NULL)))",
        id, userId, userId, userId);
  }

  public void escalateOldAlerts() {
    for (Map<String, Object> row : db.queryForList(
        "UPDATE alerts SET escalated=true,severity='CRITICAL' " +
        "WHERE status='NEW' AND severity='WARNING' AND created_at<CURRENT_TIMESTAMP-INTERVAL '5 minutes' " +
        "RETURNING message,user_id,household_id")) {
      Long recipient = row.get("user_id") == null ? null : ((Number) row.get("user_id")).longValue();
      Long householdId = row.get("household_id") == null ? null : ((Number) row.get("household_id")).longValue();
      Handler escalation = new CriticalHandler(a -> notifyHouseholdOwners(a, recipient, householdId));
      escalation.handle(new Alert((String) row.get("message"), "CRITICAL"));
    }
  }

  public void setPolicy(String policy) {
    applyPolicy(policy, null);
  }

  public void setPolicy(String policy, long householdId) {
    if (householdId <= 0) throw new IllegalArgumentException("Select a household");
    applyPolicy(policy, householdId);
  }

  public void setPolicyForUser(String policy, long userId, long householdId) {
    if (!canAccessHousehold(userId, householdId))
      throw new IllegalArgumentException("You cannot manage this household");
    applyPolicy(policy, householdId);
  }

  private void applyPolicy(String policy, Long householdId) {
    EnergyPolicy selected = EnergyPolicies.choose(policy);
    String scope = householdId == null ? "" : " AND household_id=" + householdId;
    String updateScope = householdId == null ? "" : " WHERE household_id=?";
    EnergyContext context = new EnergyContext(selected, new EnergyOperations() {
      @Override
      public void setPowerFactor(double factor) {
        String sql = "UPDATE smart_devices SET power_watts=(CASE type " +
            "WHEN 'LIGHT' THEN 10 WHEN 'THERMOSTAT' THEN 80 " +
            "WHEN 'PLUG' THEN 50 ELSE 0 END)*?" + updateScope;
        if (householdId == null) db.update(sql, factor);
        else db.update(sql, factor, householdId);
      }

      @Override
      public void turnOffTypes(String... types) {
        for (String type : types) {
          for (Long id : db.queryForList(
              "SELECT id FROM smart_devices WHERE type=? AND is_online=true" + scope + " ORDER BY id",
              Long.class, type)) {
            changePower(id, false);
          }
        }
      }
    });
    context.applyPolicy();
    String ids = householdId == null ? null : String.valueOf(householdId);
    double total = currentKwh(ids);
    double baseline = baselineKwh(ids);
    double saved = Math.max(0, baseline - total);
    db.update(
      "INSERT INTO energy_records(policy,total_kwh,saved_kwh,household_id) VALUES (?,?,?,?)",
      selected.name(), total, saved, householdId
    );
  }

  private double currentKwh() {
    return currentKwh(null);
  }

  private double currentKwh(String householdIds) {
    String scope = householdIds == null ? "" : " AND household_id IN (" + householdIds + ")";
    Double watts = db.queryForObject(
        "SELECT COALESCE(SUM(power_watts),0) FROM smart_devices WHERE is_on=true AND is_online=true" + scope,
        Double.class);
    return watts * 24.0 / 1000.0;
  }

  private double baselineKwh() {
    return baselineKwh(null);
  }

  private double baselineKwh(String householdIds) {
    String scope = householdIds == null ? "" : " AND household_id IN (" + householdIds + ")";
    Double watts = db.queryForObject(
        "SELECT COALESCE(SUM(CASE type WHEN 'LIGHT' THEN 10 WHEN 'THERMOSTAT' THEN 80 " +
        "WHEN 'PLUG' THEN 50 ELSE 0 END),0) FROM smart_devices WHERE is_online=true" + scope,
        Double.class);
    return watts * 24.0 / 1000.0;
  }

  public List<Map<String, Object>> dailyEnergyReports() {
    return db.queryForList(
        "SELECT DISTINCT ON (recorded_at::date) recorded_at::date AS day, policy, total_kwh, saved_kwh " +
        "FROM energy_records ORDER BY recorded_at::date DESC, recorded_at DESC, id DESC LIMIT 10");
  }

  public List<Map<String, Object>> dailyEnergyReports(long userId) {
    return db.queryForList(
        "SELECT day, string_agg(policy, ', ' ORDER BY policy) AS policy, " +
        "SUM(total_kwh) AS total_kwh, SUM(saved_kwh) AS saved_kwh FROM (" +
        "SELECT DISTINCT ON (household_id, recorded_at::date) household_id, " +
        "recorded_at::date AS day, policy, total_kwh, saved_kwh FROM energy_records " +
        "WHERE household_id IN (" + householdIdsForSql(userId) + ") " +
        "ORDER BY household_id, recorded_at::date DESC, recorded_at DESC, id DESC" +
        ") latest GROUP BY day ORDER BY day DESC LIMIT 10");
  }

  public Map<String, Object> dashboard() {
    return dashboard(null);
  }

  public Map<String, Object> dashboard(Long userId) {
    String ids = userId == null ? null : householdIdsForSql(userId);
    Map<String, Object> m = new HashMap<>();
    for (String t : List.of(
      "households",
      "app_users",
      "rooms",
      "smart_devices",
      "device_groups",
      "scenes",
      "automation_rules",
      "alerts"
    )) {
      String where = ids == null ? "" : switch (t) {
        case "households" -> " WHERE id IN (" + ids + ")";
        case "app_users", "rooms", "smart_devices", "device_groups", "scenes", "automation_rules" ->
            " WHERE household_id IN (" + ids + ")";
        case "alerts" -> " WHERE (household_id IN (" + ids + ") AND user_id IS NULL) OR user_id=" + userId;
        default -> "";
      };
      m.put(t, ids == null ? count(t) :
          db.queryForObject("SELECT COUNT(*) FROM " + t + where, Integer.class));
    }
    String deviceScope = ids == null ? "" : " AND household_id IN (" + ids + ")";
    String alertScope = ids == null ? "" : " AND ((household_id IN (" + ids +
        ") AND user_id IS NULL) OR user_id=" + userId + ")";
    m.put("online", db.queryForObject(
        "SELECT COUNT(*) FROM smart_devices WHERE is_online=true" + deviceScope, Integer.class));
    m.put("activeAlerts", db.queryForObject(
        "SELECT COUNT(*) FROM alerts WHERE status='NEW'" + alertScope, Integer.class));
    double baseline = ids == null ? baselineKwh() : baselineKwh(ids);
    double current = ids == null ? currentKwh() : currentKwh(ids);
    m.put("baselineKwh", baseline);
    m.put("todayKwh", current);
    m.put("savedKwh", Math.max(0, baseline - current));
    return m;
  }
}
