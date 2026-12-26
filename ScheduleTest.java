package app.quiethome.launcher;

import java.time.LocalDateTime;

class ScheduleTest {
  public static void main(String[] args) {
    LocalDateTime start = LocalDateTime.parse("2026-01-05T00:00");
    for (int m = 0; m < 2880; m++) {
      LocalDateTime t = start.plusMinutes(m);
      if (Schedule.inside("1 22:00 07:00", t) != (m >= 1320 && m < 1860))
        throw new AssertionError(t);
      if (Schedule.inside("1 09:00 10:00", t) != (m >= 540 && m < 600)) throw new AssertionError(t);
    }
    String[] expected = {"SwipeRight", "Up", "Down", "Drawer", "Back", "", "", "", "", ""};
    float[][] moves = {
      {95, 16}, {15, -92}, {3, 77}, {-99, 20}, {110, -5}, {0, -90}, {5, 4}, {76, 74}, {-70, 0},
      {10, 89}
    };
    for (int i = 0; i < moves.length; i++) {
      String action = Schedule.swipe(moves[i][0], moves[i][1], i == 4 || i == 8, i != 5, i != 9);
      if (!expected[i].equals(action)) throw new AssertionError("Gesture " + i + " " + action);
    }
    if (!Schedule.askDuration("", 30)
        || Schedule.askDuration("", 0)
        || Schedule.askDuration("0", 30)
        || !Schedule.askDuration("1", 0)) throw new AssertionError("Duration defaults");
    if (Schedule.extended(-2000, 1) != 60000
        || Schedule.extended(13000, 5) != 313000
        || Schedule.extended(0, 10) != 600000) throw new AssertionError("Extension");
    for (String url :
        new String[] {
          "http://example.com",
          "javascript:alert(1)",
          "intent://example.com",
          "file:///data",
          "https://example.com@evil.example",
          "https://bad host.com",
          ""
        }) if (!Schedule.secureAddress(url).isEmpty()) throw new AssertionError(url);
    if (!Schedule.secureAddress(" example.com/page?q=1 ").equals("https://example.com/page?q=1"))
      throw new AssertionError("Website");
    System.out.println("Schedule, gesture, session and web address checks passed");
  }
}
