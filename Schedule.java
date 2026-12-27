package app.quiethome.launcher;

import java.time.*;

final class Schedule {
  enum Gate {
    FREE,
    RUN,
    CHOOSE,
    EXPIRED,
    BLOCK,
    BUDGET,
    OVERRIDE
  }

  static Gate gate(
      boolean timed, long remaining, boolean blocked, long budget, long used, long override) {
    if (override > 0) return Gate.OVERRIDE;
    if (blocked) return Gate.BLOCK;
    if (budget > 0 && used >= budget) return Gate.BUDGET;
    if (!timed) return Gate.FREE;
    if (remaining < 0) return Gate.CHOOSE;
    return remaining == 0 ? Gate.EXPIRED : Gate.RUN;
  }

  static long debit(long balance, long elapsed) {
    return balance < 0 ? balance : Math.max(0, balance - Math.max(0, elapsed));
  }

  static long extended(long left, int minutes) {
    return Math.max(0, left) + 60000L * minutes;
  }

  static boolean askDuration(String mode, long delay) {
    return mode.equals("1") || (mode.isEmpty() && delay > 0);
  }

  static String secureAddress(String raw) {
    String url = raw.trim();
    if (!url.contains("://")) url = "https://" + url;
    try {
      java.net.URI u = new java.net.URI(url);
      if (!"https".equalsIgnoreCase(u.getScheme())
          || u.getHost() == null
          || !u.getHost().contains(".")
          || u.getRawUserInfo() != null
          || u.getPort() > 65535
          || url.length() > 4096) return "";
      return "https" + url.substring(5);
    } catch (Exception ex) {
      return "";
    }
  }

  enum Edge {
    LEFT(-1, 0),
    RIGHT(1, 0),
    BOTTOM(0, 1),
    TOP(0, -1);
    final int x, y;

    float remaining(float dx, float dy, int width, int height) {
      int extent = x == 0 ? height : width;
      return 1 - Math.max(0, Math.min(1, -(x * dx + y * dy) / Math.max(1, extent)));
    }

    Edge(int x, int y) {
      this.x = x;
      this.y = y;
    }
  }

  static Edge edge(String gesture, boolean motion) {
    if (!motion) return null;
    switch (gesture) {
      case "SwipeLeft":
        return Edge.RIGHT;
      case "SwipeRight":
        return Edge.LEFT;
      case "Up":
        return Edge.BOTTOM;
      case "Down":
        return Edge.TOP;
      default:
        return null;
    }
  }

  static String settingsNavigation(String key, boolean settings) {
    if (!settings) return key;
    return key.equals("Back") ? "ToApps" : key.equals("Settings") ? "Dashboard" : "";
  }

  static String swipe(float dx, float dy, boolean drawer, boolean up, boolean down) {
    return gesture(dx, dy, drawer, up, down, 46);
  }

  static String gesture(
      float dx, float dy, boolean drawer, boolean up, boolean down, float threshold) {
    float h = Math.abs(dx), v = Math.abs(dy);
    if (h >= threshold && h > v * 1.3f)
      return drawer ? (dx > 0 ? "Back" : "Settings") : (dx > 0 ? "SwipeRight" : "Drawer");
    if (!drawer && v >= threshold && v > h * 1.3f) {
      if (dy < 0 && up) return "Up";
      if (dy > 0 && down) return "Down";
    }
    return "";
  }

  static boolean inside(String s, LocalDateTime date) {
    String[] parts = s.split(" ");
    LocalTime from = LocalTime.parse(parts[1]),
        to = LocalTime.parse(parts[2]),
        t = date.toLocalTime();
    boolean early = t.isBefore(to), late = !t.isBefore(from), overnight = from.isAfter(to);
    return (overnight ? late || early : late && early)
        && parts[0].contains(
            "" + date.minusDays(overnight && early ? 1 : 0).getDayOfWeek().getValue());
  }
}
