package app.quiethome.launcher;

import java.time.*;

final class Schedule {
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
