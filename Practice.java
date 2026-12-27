package app.quiethome.launcher;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;

public final class Practice extends BroadcastReceiver {
  static final String OPEN = "app.quiethome.launcher.PRACTICE", CHANNEL = "practice";
  static final int ID = 927;
  static final String FOCUS = "Pomodoro", WATCH = "Stopwatch", BREAK = "Break";

  static SharedPreferences data(Context c) {
    return c.getSharedPreferences("practice", 0);
  }

  static PendingIntent alarm(Context c) {
    return PendingIntent.getBroadcast(
        c, ID, new Intent(c, Practice.class), PendingIntent.FLAG_IMMUTABLE);
  }

  static void cancel(Context c) {
    c.getSystemService(AlarmManager.class).cancel(alarm(c));
    c.getSystemService(NotificationManager.class).cancel(ID);
  }

  static void reset(Context c) {
    cancel(c);
    data(c).edit().clear().apply();
  }

  static String mode(Context c) {
    return data(c).getString("mode", "");
  }

  static long segment(Context c) {
    SharedPreferences p = data(c);
    if (!p.contains("start") || !SessionAlarm.boot(c).equals(p.getString("boot", ""))) return 0;
    long ms = Math.max(0, SystemClock.elapsedRealtime() - p.getLong("start", 0));
    long limit = p.getLong("limit", 0);
    return limit == 0 ? ms : Math.min(ms, Math.max(0, limit - p.getLong("saved", 0)));
  }

  static long elapsed(Context c) {
    return data(c).getLong("saved", 0) + segment(c);
  }

  static boolean finished(Context c) {
    long limit = data(c).getLong("limit", 0);
    return limit > 0 && elapsed(c) >= limit;
  }

  static void start(Context c, String kind, String name, int habit, long limit) {
    cancel(c);
    data(c)
        .edit()
        .putString("mode", kind)
        .putString("name", name)
        .putInt("habit", habit)
        .putLong("saved", 0)
        .putLong("limit", limit)
        .remove("start")
        .apply();
    resume(c);
  }

  static void resume(Context c) {
    SharedPreferences p = data(c);
    if (mode(c).isEmpty() || finished(c) || p.contains("start")) return;
    long now = SystemClock.elapsedRealtime();
    p.edit()
        .putLong("start", now)
        .putLong("wall", System.currentTimeMillis())
        .putString("boot", SessionAlarm.boot(c))
        .apply();
    long remaining = p.getLong("limit", 0) - p.getLong("saved", 0);
    if (remaining <= 0) return;
    AlarmManager am = c.getSystemService(AlarmManager.class);
    if (am.canScheduleExactAlarms())
      try {
        am.setExactAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP, now + remaining, alarm(c));
        return;
      } catch (SecurityException ignored) {
      }
    am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, now + remaining, alarm(c));
  }

  // Slice each running interval at local midnight. Paused time never enters the log.
  static void split(Map<String, Long> out, long wall, long length, String kind, String name) {
    ZoneId zone = ZoneId.systemDefault();
    while (length > 0) {
      LocalDate day = Instant.ofEpochMilli(wall).atZone(zone).toLocalDate();
      long span =
          Math.min(length, day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - wall);
      String key = "log" + day + "|" + kind + "|" + name;
      out.put(key, out.getOrDefault(key, 0L) + span);
      wall += span;
      length -= span;
    }
  }

  static void pause(Context c) {
    SharedPreferences p = data(c);
    if (!p.contains("start")) return;
    long ms = segment(c);
    Map<String, Long> parts = new HashMap<>();
    split(parts, p.getLong("wall", 0), ms, mode(c), p.getString("name", ""));
    SharedPreferences.Editor e =
        p.edit().remove("start").putLong("saved", p.getLong("saved", 0) + ms);
    for (String k : parts.keySet()) e.putLong(k, p.getLong(k, 0) + parts.get(k));
    if (finished(c) && mode(c).equals(FOCUS)) {
      String key =
          "round"
              + Instant.ofEpochMilli(p.getLong("wall", 0) + ms)
                  .atZone(ZoneId.systemDefault())
                  .toLocalDate();
      e.putInt(key, p.getInt(key, 0) + 1);
    }
    String cutoff = LocalDate.now().minusDays(27).toString();
    for (String k : p.getAll().keySet())
      if ((k.startsWith("log") && k.substring(3).compareTo(cutoff) < 0)
          || (k.startsWith("round") && k.substring(5).compareTo(cutoff) < 0)) e.remove(k);
    e.apply();
    cancel(c);
  }

  static void stop(Context c) {
    pause(c);
    cancel(c);
    data(c)
        .edit()
        .remove("mode")
        .remove("name")
        .remove("habit")
        .remove("limit")
        .remove("saved")
        .remove("wall")
        .remove("boot")
        .apply();
  }

  static void reconcile(Context c) {
    SharedPreferences p = data(c);
    if (p.contains("start") && !SessionAlarm.boot(c).equals(p.getString("boot", ""))) pause(c);
    if (p.contains("start") && finished(c)) new Practice().onReceive(c, new Intent());
  }

  public void onReceive(Context c, Intent i) {
    if (!data(c).contains("start") || !finished(c)) return;
    pause(c);
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    nm.createNotificationChannel(
        new NotificationChannel(
            CHANNEL, "Focus and break timers", NotificationManager.IMPORTANCE_HIGH));
    if (!nm.areNotificationsEnabled()) return;
    PendingIntent tap =
        PendingIntent.getActivity(
            c, ID, new Intent(c, Home.class).setAction(OPEN), PendingIntent.FLAG_IMMUTABLE);
    nm.notify(
        ID,
        new Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(mode(c) + " complete")
            .setContentText(
                mode(c).equals(BREAK) ? "Ready for another round?" : "Time for a break.")
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build());
  }

  static String clock(long ms) {
    long s = Math.max(0, ms) / 1000;
    return String.format(Locale.getDefault(), "%02d:%02d", s / 60, s % 60);
  }

  static void shortcuts(Home h, LinearLayout b) {
    reconcile(h);
    if (mode(h).isEmpty()) tools(h, b, null);
    else h.tile(b, mode(h) + "  ·  " + data(h).getString("name", "") + "  ›", () -> screen(h));
  }

  static void tools(Home h, LinearLayout b, Habits.Item item) {
    LinearLayout row = Dashboard.pair(h, b);
    if (!mode(h).isEmpty()) {
      h.button(row, "View current timer", 16, h.accent, () -> screen(h));
      return;
    }
    for (String kind : new String[] {FOCUS, WATCH}) {
      TextView t =
          h.button(
              row,
              kind,
              16,
              h.accent,
              () -> {
                if (item != null) setup(h, kind, item.name, item.id);
                else
                  h.ask(
                      "Activity name",
                      kind,
                      48,
                      s -> {
                        if (!s.isEmpty()) setup(h, kind, s, 0);
                      });
              });
      t.setBackground(h.round(h.surface(), 16));
      if (kind.equals(FOCUS)) Dashboard.space(h, row, 10);
    }
  }

  static void setup(Home h, String kind, String name, int habit) {
    if (!mode(h).isEmpty()) {
      screen(h);
      return;
    }
    if (!h.dashboard) h.openDashboard(false);
    LinearLayout b = h.panel(name);
    SharedPreferences p = data(h);
    if (kind.equals(FOCUS)) {
      for (String key : new String[] {"Focus", "Break"}) {
        int n = p.getInt(key, key.equals("Focus") ? 25 : 5);
        h.tile(
            b,
            key + "  ·  " + n + " min",
            () ->
                h.minutes(
                    key + " minutes",
                    n,
                    120,
                    v -> {
                      p.edit().putInt(key, v).apply();
                      setup(h, kind, name, habit);
                    }));
      }
      h.button(b, "Notifications & precise alarms", 15, h.muted, h::timerSettings);
    } else h.txt(b, "Count up from zero. Pause whenever you need to.", 16, h.muted);
    h.primary(
        h.tile(
            b,
            "Start " + kind,
            () -> {
              if (mode(h).isEmpty())
                start(
                    h, kind, name, habit, kind.equals(FOCUS) ? p.getInt("Focus", 25) * 60000L : 0);
              screen(h);
            }));
    Dashboard.edit(h, b);
  }

  static void screen(Home h) {
    reconcile(h);
    if (!h.dashboard || h.analyticsTab) h.openDashboard(false);
    String kind = mode(h);
    if (kind.isEmpty()) {
      Habits.show(h);
      return;
    }
    SharedPreferences p = data(h);
    String name = p.getString("name", "");
    int habit = p.getInt("habit", 0);
    long limit = p.getLong("limit", 0);
    boolean done = finished(h), running = p.contains("start");
    LinearLayout b = h.panel(name);
    h.txt(b, kind + (done ? " complete" : running ? "" : " paused"), 18, h.accent).setGravity(17);
    TextView dial =
        new TextView(h) {
          Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);

          protected void onDraw(Canvas c) {
            float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) - h.dp(12);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(h.dp(4));
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setColor(h.surface());
            c.drawCircle(x, y, r, pen);
            pen.setColor(h.accent);
            float part = limit == 0 ? (elapsed(h) % 60000) / 60000f : elapsed(h) / (float) limit;
            c.drawArc(x - r, y - r, x + r, y + r, -90, 360 * part, false, pen);
            super.onDraw(c);
          }

          public void tick() {
            if (!isAttachedToWindow()) return;
            if (h.live) {
              if (running && finished(h)) {
                screen(h);
                return;
              }
              long ms = elapsed(h);
              setText(clock(limit == 0 ? ms : limit - ms + 999));
              invalidate();
            }
            if (running) postDelayed(this::tick, h.live ? 250 : 1000);
          }

          protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            post(this::tick);
          }
        };
    dial.setGravity(17);
    dial.setTextColor(h.ink);
    dial.setTextSize(42);
    dial.setTypeface(Typeface.create("sans-serif-light", 0));
    b.addView(dial, -1, h.dp(224));
    if (done) {
      boolean rest = kind.equals(FOCUS);
      String next = rest ? BREAK : FOCUS;
      int minutes = p.getInt(rest ? "Break" : "Focus", rest ? 5 : 25);
      h.primary(
          h.tile(
              b,
              "Start " + minutes + " min " + (rest ? "break" : "focus"),
              () -> {
                start(h, next, name, habit, minutes * 60000L);
                screen(h);
              }));
    } else {
      h.primary(
          h.tile(
              b,
              running ? "Pause" : "Resume",
              () -> {
                if (running) pause(h);
                else resume(h);
                screen(h);
              }));
    }
    for (Habits.Item a : Habits.list(h))
      if (a.id == habit) {
        if (h.visible(a.key) && !done) h.tile(b, "Open " + h.label(a.key), () -> h.open(a.key));
        if (!a.due.toLocalDate().isAfter(LocalDate.now()))
          h.tile(
              b,
              "Finish & mark habit done",
              () -> {
                stop(h);
                a.complete(h);
                Habits.show(h);
              });
      }
    h.tile(
        b,
        "Finish & save time",
        () -> {
          stop(h);
          Habits.show(h);
        });
    Dashboard.edit(h, b);
  }

  static void summary(Home h, LinearLayout b, LocalDate today) {
    reconcile(h);
    SharedPreferences p = data(h);
    Map<String, Long> logs = new HashMap<>(), activities = new LinkedHashMap<>();
    for (Map.Entry<String, ?> e : p.getAll().entrySet())
      if (e.getKey().startsWith("log")) logs.put(e.getKey(), (Long) e.getValue());
    split(logs, p.getLong("wall", 0), segment(h), mode(h), p.getString("name", ""));
    Map<String, Integer> completions = new LinkedHashMap<>();
    for (Map.Entry<String, ?> e : Habits.prefs(h).getAll().entrySet()) {
      String k = e.getKey();
      if (k.startsWith("completed")
          && k.substring(9, 19).compareTo(today.minusDays(6).toString()) >= 0
          && k.substring(9, 19).compareTo(today.toString()) <= 0) {
        String name = k.substring(20);
        completions.put(name, completions.getOrDefault(name, 0) + (Integer) e.getValue());
      }
    }
    long focus = 0, watch = 0, rest = 0;
    int rounds = 0;
    long[] days = new long[7];
    for (int i = 0; i < 7; i++) {
      LocalDate date = today.minusDays(6 - i);
      rounds += p.getInt("round" + date, 0);
      for (String key : logs.keySet())
        if (key.startsWith("log" + date + "|")) {
          String[] fields = key.split("[|]", 3);
          long ms = logs.get(key);
          if (fields[1].equals(BREAK)) {
            rest += ms;
            continue;
          }
          if (fields[1].equals(FOCUS)) focus += ms;
          else watch += ms;
          days[i] += ms;
          activities.put(fields[2], activities.getOrDefault(fields[2], 0L) + ms);
        }
    }
    Dashboard.space(h, b, 15);
    Dashboard.text(h, b, "Activities", 22, h.ink, true);
    Dashboard.text(h, b, "Timed separately from app usage", 14, h.muted, false);
    if (!activities.isEmpty()) {
      Dashboard.space(h, b, 10);
      Analytics.chart(h, b, days, today);
    }
    LinearLayout pair = Dashboard.pair(h, b);
    Dashboard.card(h, pair, FOCUS, Analytics.duration(focus), () -> Habits.show(h));
    Dashboard.card(h, pair, WATCH, Analytics.duration(watch), () -> Habits.show(h));
    h.txt(b, rounds + " focus rounds  ·  " + Analytics.duration(rest) + " on breaks", 14, h.muted);
    for (String name : completions.keySet()) activities.putIfAbsent(name, 0L);
    for (String name : activities.keySet()) {
      long n = activities.get(name);
      h.txt(
          b,
          name
              + (n > 0 ? "  ·  " + (n < 60000 ? clock(n) : Analytics.duration(n)) : "")
              + (completions.containsKey(name) ? "  ·  " + completions.get(name) + " done" : ""),
          16,
          h.ink);
      if (n > 0) Analytics.bar(h, b, n, focus + watch);
    }
  }
}
