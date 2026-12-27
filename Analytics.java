package app.quiethome.launcher;

import android.content.SharedPreferences;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.*;

final class Analytics {
  static void archive(SharedPreferences p, String id, LocalDate day) {
    String previous = p.getString("day" + id, "");
    if (previous.isEmpty() || previous.equals(day.toString())) return;
    SharedPreferences.Editor e = p.edit();
    String cutoff = day.minusDays(14).toString();
    if (previous.compareTo(cutoff) >= 0)
      e.putLong("history" + previous + id, p.getLong("used" + id, 0));
    for (String k : p.getAll().keySet())
      if (k.startsWith("history") && k.substring(7).compareTo(cutoff) < 0) e.remove(k);
    e.apply();
  }

  static long usage(SharedPreferences p, String id, LocalDate day) {
    return day.toString().equals(p.getString("day" + id, ""))
        ? p.getLong("used" + id, 0)
        : p.getLong("history" + day + id, 0);
  }

  static String duration(long ms) {
    long m = ms / 60000;
    return m == 0 && ms > 0 ? "<1 min" : (m >= 60 ? m / 60 + " h " : "") + m % 60 + " min";
  }

  static void bar(Home h, LinearLayout b, long amount, long total) {
    FrameLayout f = new FrameLayout(h);
    f.setBackground(h.round(h.surface(), 6));
    View line = new View(h);
    line.setBackground(h.round(h.accent, 6));
    f.addView(line, 0, -1);
    f.addOnLayoutChangeListener(
        (v, l, t, r, bottom, ol, ot, or, ob) -> {
          int w = (int) ((r - l) * Math.min(1, amount / (double) Math.max(1, total)));
          if (w != line.getLayoutParams().width) {
            line.getLayoutParams().width = w;
            line.requestLayout();
          }
        });
    b.addView(f, -1, h.dp(5));
  }

  static void chart(Home h, LinearLayout b, long[] values, LocalDate today) {
    long peak = 1;
    for (long n : values) peak = Math.max(peak, n);
    LinearLayout row = h.box(true);
    row.setBackground(h.round(h.surface(), 20));
    row.setPadding(0, h.dp(18), 0, 0);
    b.addView(row);
    for (int i = 0; i < 7; i++) {
      LocalDate date = today.minusDays(6 - i);
      LinearLayout col = h.box(false);
      col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
      h.flex(row, col);
      View fill = new View(h);
      fill.setBackground(h.round(values[i] == 0 ? h.muted : h.accent, 4));
      col.addView(fill, h.dp(14), h.dp(2 + (int) (82 * values[i] / peak)));
      h.txt(
          col,
          date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.getDefault()),
          11,
          i == 6 ? h.accent : h.ink);
      col.setContentDescription(Habits.date(date) + ", " + duration(values[i]));
      String label = Habits.date(date) + "  ·  " + duration(values[i]);
      col.setOnClickListener(v -> h.toast(label));
    }
    row.setGravity(Gravity.BOTTOM);
  }

  static void show(Home h) {
    LinearLayout b = h.panel("Analytics");
    LocalDate today = LocalDate.now();
    SharedPreferences p = Focus.data(h);
    long[] totals = new long[7];
    Map<String, Long> times = new HashMap<>();
    Set<String> seen = new HashSet<>();
    long change = 0;
    int pairs = 0, done = 0;
    for (int i = 0; i < 7; i++) done += Habits.prefs(h).getInt("done" + today.minusDays(i), 0);
    for (String k : h.apps.keySet()) {
      String id = h.pkg(k);
      if (!h.visible(k)
          || h.site(k)
          || h.websites.containsKey(k)
          || h.safe.contains(id)
          || !seen.add(id)) continue;
      long sum = 0;
      for (int i = 0; i < 7; i++) {
        long value = usage(p, id, today.minusDays(i));
        sum += value;
        totals[6 - i] += value;
        LocalDate end = today.minusDays(i + 1);
        long recent = usage(p, id, end), old = usage(p, id, end.minusDays(7));
        if (old > 0 && recent > 0) {
          change += old - recent;
          pairs++;
        }
      }
      if (sum > 0 || h.promptForTime(id) || h.number("budget" + id) > 0) times.put(k, sum);
    }
    h.txt(b, duration(totals[6]) + " today  ·  Tracked apps", 18, h.ink);
    chart(h, b, totals, today);
    h.txt(b, "Estimated time saved", 15, h.muted);
    h.txt(b, pairs == 0 ? "Building a baseline" : duration(Math.max(0, change)), 25, h.accent);
    h.txt(
        b,
        "Last 7 complete days vs the previous week. Only weekdays with recorded use of the same app"
            + " in both weeks count.",
        14,
        h.muted);
    h.tile(b, "Habits done  ·  " + done + " in 7 days", () -> Habits.show(h));
    h.txt(b, "Time per app  ·  Last 7 days", 18, h.ink);
    if (!h.usageReady() && !Focus.ready())
      h.tile(b, "Set up foreground tracking", h::compatibilitySettings);
    List<String> keys = new ArrayList<>(times.keySet());
    keys.sort((x, y) -> Long.compare(times.get(y), times.get(x)));
    for (String k : keys) {
      h.button(
          b, h.drawerName(k) + "  ·  " + duration(times.get(k)), 17, h.ink, () -> detail(h, k));
      bar(h, b, times.get(k), times.get(keys.get(0)));
    }
    h.tile(b, "＋  Set app limits", () -> Habits.pick(h, k -> detail(h, k)));
    h.present(b);
  }

  static void detail(Home h, String k) {
    String id = h.pkg(k);
    LinearLayout b = h.panel(h.drawerName(k));
    SharedPreferences p = Focus.data(h);
    long used = usage(p, id, LocalDate.now()),
        limit = h.number("budget" + id),
        preset = h.number("preset" + id);
    h.txt(
        b,
        duration(used)
            + " today"
            + (limit > 0 ? "  ·  " + duration(Math.max(0, limit * 60000 - used)) + " left" : ""),
        16,
        h.accent);
    if (limit > 0) bar(h, b, used, limit * 60000);
    if (!h.allowed(k))
      h.txt(b, "Limits need active launch rules and a non-essential app.", 15, h.muted);
    if (!h.foregroundApp(k))
      h.tile(b, "Daily limits need foreground tracking", h::compatibilitySettings);
    h.tile(
        b,
        "Daily limit  ·  " + (limit == 0 ? "Off" : duration(limit * 60000)),
        () ->
            h.minutes(
                "Daily limit in minutes",
                limit == 0 ? 60 : (int) limit,
                1440,
                n -> {
                  h.put("budget" + id, "" + n);
                  detail(h, k);
                }));
    if (limit > 0)
      h.button(
          b,
          "Remove daily limit",
          14,
          h.muted,
          () -> {
            h.put("budget" + id, "");
            detail(h, k);
          });
    h.tile(
        b,
        "Session timer  ·  "
            + (!h.promptForTime(id)
                ? "Off"
                : preset == 0 ? "Ask each time" : preset + " min preset"),
        () ->
            h.minutes(
                "Suggested session in minutes",
                preset == 0 ? 15 : (int) preset,
                180,
                n -> {
                  h.put("timed" + id, "1");
                  h.put("preset" + id, "" + n);
                  detail(h, k);
                }));
    if (h.promptForTime(id)) {
      h.txt(b, "Choose the suggested duration or a different time at launch.", 14, h.muted);
      long left = p.getLong("left" + id, -1);
      if (h.foregroundApp(k) && left >= 0)
        h.tile(
            b,
            "Remaining session  ·  " + duration(left),
            () ->
                h.minutes(
                    "Minutes remaining",
                    (int) Math.min(180, Math.max(1, (left + 59999) / 60000)),
                    180,
                    n -> {
                      p.edit().putLong("left" + id, n * 60000L).remove("cool" + id).apply();
                      detail(h, k);
                    }));
      h.button(
          b,
          "Turn off session timer",
          14,
          h.muted,
          () -> {
            h.put("timed" + id, "0");
            h.put("preset" + id, "");
            p.edit().remove("left" + id).remove("cool" + id).apply();
            if (h.pkg(SessionAlarm.key(h)).equals(id)) SessionAlarm.clear(h);
            detail(h, k);
          });
    }
    h.tile(b, "Opening pause & other rules", () -> h.rules(k));
    h.button(b, "Back to analytics", 16, h.accent, () -> show(h));
    h.present(b);
  }
}
