package app.quiethome.launcher;

import java.time.LocalDateTime;

class ScheduleTest {
  public static void main(String[] args) {
    // A link has no launcher delay. It enters the same gate as a notification or Recents.
    if (Schedule.gate(true, -1, false, 0, 0, 0) != Schedule.Gate.CHOOSE
        || Schedule.gate(false, -1, false, 0, 0, 0) != Schedule.Gate.FREE)
      throw new AssertionError("External entry");
    long a = 600000, b = 120000;
    a = Schedule.debit(a, 180000);
    b = Schedule.debit(b, 90000);
    if (a != 420000
        || b != 30000
        || Schedule.debit(a, 0) != a
        || Schedule.gate(true, a, false, 0, 0, 0) != Schedule.Gate.RUN)
      throw new AssertionError("Independent foreground balances");
    if (Schedule.debit(-1, 100) != -1
        || Schedule.debit(a, 500000) != 0
        || Schedule.gate(true, 0, false, 0, 0, 0) != Schedule.Gate.EXPIRED)
      throw new AssertionError("Expiry");
    for (long balance : new long[] {-1, 0, 60000}) {
      if (Schedule.gate(true, balance, true, 0, 0, 0) != Schedule.Gate.BLOCK
          || Schedule.gate(true, balance, false, 60000, 60000, 0) != Schedule.Gate.BUDGET
          || Schedule.gate(true, balance, true, 60000, 60000, 1) != Schedule.Gate.OVERRIDE
          || Schedule.gate(true, balance, true, 60000, 60000, Schedule.debit(300000, 300000))
              != Schedule.Gate.BLOCK)
        throw new AssertionError("Block, cooldown, daily budget and temporary override");
    }
    if (Schedule.gate(false, -1, false, 1000, 1000, 0) != Schedule.Gate.BUDGET
        || Schedule.gate(false, -1, false, 1000, 0, 0) != Schedule.Gate.FREE)
      throw new AssertionError("Budget-only app");
    System.out.println("Session gates, balances, limits and overrides passed");
    for (int i = 0; i < Sky.LOOP_MS; i++) {
      if (Sky.phase(i) != Sky.phase(i + Sky.LOOP_MS) || Sky.phase(i) != Sky.phase(i + 5000000000L))
        throw new AssertionError("Phase drift");
    }
    java.time.format.DateTimeFormatter clock =
        java.time.format.DateTimeFormatter.ofPattern(Sky.CLOCK_12, java.util.Locale.US);
    java.time.format.DateTimeFormatter clock24 =
        java.time.format.DateTimeFormatter.ofPattern(Sky.CLOCK_24, java.util.Locale.US);
    for (int m = 0; m < 1440; m++) {
      java.time.LocalTime time = java.time.LocalTime.of(m / 60, m % 60);
      if (!clock24.format(time).equals(time.toString()))
        throw new AssertionError("24-hour clock " + m);
      String expectedClock = (1 + (m / 60 + 11) % 12) + ":" + (m % 60 < 10 ? "0" : "") + m % 60;
      if (!clock.format(java.time.LocalTime.of(m / 60, m % 60)).equals(expectedClock))
        throw new AssertionError("Clock " + m);
    }
    System.out.println("20,000 loop phases and 2,880 dial times passed");
    LocalDateTime start = LocalDateTime.parse("2026-01-05T00:00");
    for (int m = 0; m < 2880; m++) {
      LocalDateTime t = start.plusMinutes(m);
      if (Schedule.inside("1 22:00 07:00", t) != (m >= 1320 && m < 1860))
        throw new AssertionError(t);
      if (Schedule.inside("1 09:00 10:00", t) != (m >= 540 && m < 600)) throw new AssertionError(t);
    }
    String[] gestures = {"SwipeLeft", "SwipeRight", "Up", "Down"};
    int[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    for (int i = 0; i < gestures.length; i++) {
      Schedule.Edge edge = Schedule.edge(gestures[i], true);
      int width = 1080, height = 2400;
      int span = edge.x == 0 ? height : width;
      for (int pixels = -20; pixels <= span + 20; pixels++) {
        float fraction = edge.remaining(-edge.x * pixels, -edge.y * pixels, width, height);
        float shown = (1 - fraction) * span;
        if (Math.abs(shown - Math.max(0, Math.min(span, pixels))) > .001f)
          throw new AssertionError(gestures[i] + " drag " + pixels);
      }
      if (edge.x != offsets[i][0]
          || edge.y != offsets[i][1]
          || Schedule.edge(gestures[i], false) != null) throw new AssertionError(gestures[i]);
    }
    for (String g : new String[] {"", "Drawer", "Back"})
      if (Schedule.edge(g, true) != null) throw new AssertionError(g);
    if (!Schedule.gesture(-16, 0, false, true, true, 12).equals("Drawer")
        || !Schedule.swipe(-16, 0, false, true, true).isEmpty()
        || !Schedule.swipe(-46, 0, false, true, true).equals("Drawer")
        || !Schedule.gesture(0, -35, false, false, true, 12).isEmpty())
      throw new AssertionError("Preview, release or scrolling threshold");
    System.out.println("Four proportional drags, bounds, thresholds and reduced motion passed");
    String[] expected = {"SwipeRight", "Up", "Down", "Drawer", "Back", "", "", "", "Settings", ""};
    float[][] moves = {
      {95, 16}, {15, -92}, {3, 77}, {-99, 20}, {110, -5}, {0, -90}, {5, 4}, {76, 74}, {-70, 0},
      {10, 89}
    };
    for (int i = 0; i < moves.length; i++) {
      String action = Schedule.swipe(moves[i][0], moves[i][1], i == 4 || i == 8, i != 5, i != 9);
      if (!expected[i].equals(action)) throw new AssertionError("Gesture " + i + " " + action);
    }
    if (!Schedule.settingsNavigation(Schedule.swipe(-90, 0, true, false, false), false)
            .equals("Settings")
        || !Schedule.settingsNavigation(Schedule.swipe(90, 0, true, false, false), true)
            .equals("ToApps")
        || !Schedule.settingsNavigation(Schedule.swipe(-90, 0, true, false, false), true)
            .equals("Dashboard")) throw new AssertionError("All apps and Settings navigation");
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
    int[] codes = {0, 1, 2, 3, 45, 48, 51, 61, 67, 71, 77, 80, 82, 85, 86, 95, 99};
    int[] skies = {0, 1, 1, 1, 2, 2, 3, 3, 3, 4, 4, 3, 3, 4, 4, 5, 5};
    for (int i = 0; i < codes.length; i++)
      if (Sky.condition(codes[i]) != skies[i]) throw new AssertionError("Weather " + codes[i]);
    for (int m = 0; m < 1440; m++) {
      if (Sky.daylight(m, 361, 1090) != (m >= 361 && m < 1090)) throw new AssertionError("Sunrise");
      if (Sky.daylight(m, 1320, 300) != (m >= 1320 || m < 300))
        throw new AssertionError("Overnight");
    }
    if (Sky.fresh(10800001, 1) || !Sky.fresh(50000, 1) || Sky.due(50000, 1) || !Sky.due(1800001, 1))
      throw new AssertionError("Weather cache");
    if (!Sky.sameWebPackage("org.chromium.webapk.foo/A", "org.chromium.webapk.foo/B")
        || Sky.sameWebPackage("org.chromium.webapk.foo/A", "org.chromium.webapk.bar/A")
        || Sky.sameWebPackage("com.android.chrome/@one", "com.android.chrome/@two"))
      throw new AssertionError("App aliases");
    System.out.println(
        "Schedule, gestures, timers, web addresses, sky and WebAPK identity checks passed");
  }
}
