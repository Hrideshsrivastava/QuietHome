package app.quiethome.launcher;

import java.time.*;

final class Sky {
  static final String CLOCK_12 = "h:mm", CLOCK_24 = "HH:mm";
  static final int LOOP_MS = 20_000;

  // Wrap integer time first so long uptimes never reduce animation precision.
  static float phase(long millis) {
    return Math.floorMod(millis, (long) LOOP_MS) / (float) LOOP_MS;
  }

  static float fade(float distance, float width) {
    float u = Math.min(1, Math.max(0, distance / width));
    return u * u * (3 - 2 * u);
  }

  static final String[] NAMES = {"Clear", "Clouds", "Fog", "Rain", "Snow", "Storm"};

  // Clear, cloud, fog, rain, snow, storm, dawn, dusk. Paper uses deeper hues.
  private static final int[][] PALETTES = {
    {
      0xffffcf79, 0xffa7c8e0, 0xffaad6c9, 0xff77caff, 0xffc7eaff, 0xffc4a9ff, 0xffffb47a, 0xffff9986
    },
    {0xffb3bdff, 0xffaaaadf, 0xff99c3c5, 0xff88acff, 0xffc1d6ff, 0xffb797ff},
    {
      0xff804d06, 0xff315976, 0xff246256, 0xff075f8c, 0xff23617b, 0xff62408e, 0xff934717, 0xff9a3934
    },
    {0xff474994, 0xff514e78, 0xff305f64, 0xff255490, 0xff36567a, 0xff593893}
  };

  static int accent(int condition, int minute, int rise, int set, boolean night, boolean paper) {
    int index = condition >= 0 && condition < NAMES.length ? condition : 0;
    if (index == 0 && !night) {
      if (Math.floorMod(minute - rise, 1440) < 120) index = 6;
      else if (Math.floorMod(set - minute, 1440) <= 120) index = 7;
    }
    return PALETTES[(paper ? 2 : 0) + (night ? 1 : 0)][index];
  }

  static boolean webPackage(String k) {
    int slash = k.indexOf('/');
    return slash > 0 && k.substring(0, slash).contains(".webapk.") && !k.contains("/@");
  }

  static boolean sameWebPackage(String a, String b) {
    return webPackage(a)
        && webPackage(b)
        && a.substring(0, a.indexOf('/')).equals(b.substring(0, b.indexOf('/')));
  }

  static int condition(int code) {
    if (code >= 95 && code <= 99) return 5;
    if ((code >= 71 && code <= 77) || code == 85 || code == 86) return 4;
    if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return 3;
    if (code == 45 || code == 48) return 2;
    return code >= 1 && code <= 3 ? 1 : 0;
  }

  static int minutes(LocalTime time) {
    return time.getHour() * 60 + time.getMinute();
  }

  static boolean daylight(int minute, int rise, int set) {
    return rise <= set ? minute >= rise && minute < set : minute >= rise || minute < set;
  }

  static boolean fresh(long now, long saved) {
    return saved > 0 && now >= saved && now - saved < 10800000L;
  }

  static boolean due(long now, long attempt) {
    return attempt <= 0 || now < attempt || now - attempt >= 1800000L;
  }
}
