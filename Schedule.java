package app.quiethome.launcher;

import java.time.*;

final class Schedule {
  static String swipe(float dx, float dy, boolean drawer, boolean up, boolean down) {
    float h = Math.abs(dx), v = Math.abs(dy);
    if (h >= 46 && h > v * 1.3f)
      return drawer ? (dx > 0 ? "Back" : "") : (dx > 0 ? "SwipeRight" : "Drawer");
    if (!drawer && v >= 46 && v > h * 1.3f) {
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
