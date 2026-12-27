package app.quiethome.launcher;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.text.format.DateFormat;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;

public final class Habits extends BroadcastReceiver {
  static final String OPEN = "app.quiethome.launcher.HABIT", CHANNEL = "habits";

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("habits", 0);
  }

  static class Item {
    int id, days = 127;
    String name, key, state = "";
    LocalTime time = LocalTime.of(8, 0);
    LocalDateTime due;

    Item(String k, String n) {
      key = k;
      name = n;
    }

    Item(SharedPreferences p, int i) {
      id = i;
      key = p.getString("key" + i, "");
      name = p.getString("name" + i, "");
      days = p.getInt("days" + i, 127);
      time = LocalTime.parse(p.getString("time" + i, "08:00"));
      due = LocalDateTime.parse(p.getString("due" + i, "2000-01-01T00:00"));
      state = p.getString("state" + i, "");
    }

    boolean occurs(LocalDate date) {
      return (days & (1 << (date.getDayOfWeek().getValue() - 1))) != 0;
    }

    LocalDateTime next(LocalDateTime after) {
      for (int i = 0; i <= 7; i++) {
        LocalDate date = after.toLocalDate().plusDays(i);
        if (occurs(date) && date.atTime(time).isAfter(after)) return date.atTime(time);
      }
      throw new IllegalStateException("Choose a weekday");
    }

    void save(Context c, LocalDateTime when) {
      SharedPreferences p = prefs(c);
      if (id == 0) id = p.getInt("counter", 0) + 1;
      due = when;
      state = "";
      p.edit()
          .putInt("counter", Math.max(id, p.getInt("counter", 0)))
          .putString("key" + id, key)
          .putString("name" + id, name)
          .putInt("days" + id, days)
          .putString("time" + id, time.toString())
          .putString("due" + id, when.toString())
          .remove("state" + id)
          .putLong("start" + id, System.currentTimeMillis())
          .apply();
      cancel(c);
      arm(c);
    }

    PendingIntent alarm(Context c) {
      return PendingIntent.getBroadcast(
          c, id, new Intent(c, Habits.class).putExtra("habit", id), PendingIntent.FLAG_IMMUTABLE);
    }

    void cancel(Context c) {
      if (HabitBanner.active != null && HabitBanner.active.habit == id) HabitBanner.clear();
      c.getSystemService(AlarmManager.class).cancel(alarm(c));
      c.getSystemService(NotificationManager.class).cancel(CHANNEL, id);
    }

    void delete(Context c) {
      cancel(c);
      SharedPreferences.Editor e = prefs(c).edit();
      for (String k : new String[] {"key", "name", "days", "time", "due", "state", "start", "last"})
        e.remove(k + id);
      e.apply();
    }

    void arm(Context c) {
      LocalDateTime now = LocalDateTime.now();
      LocalDateTime target = due.isAfter(now) ? due : next(now);
      long ms = target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
      AlarmManager am = c.getSystemService(AlarmManager.class);
      if (am.canScheduleExactAlarms())
        try {
          am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, alarm(c));
          return;
        } catch (SecurityException revoked) {
        }
      am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, alarm(c));
    }

    void notifyUser(Context c) {
      notifyUser(c, false);
    }

    void notifyUser(Context c, boolean scheduled) {
      NotificationManager nm = c.getSystemService(NotificationManager.class);
      nm.createNotificationChannel(
          new NotificationChannel(CHANNEL, "Habit reminders", NotificationManager.IMPORTANCE_HIGH));
      boolean banner = scheduled && !state.equals("review") && HabitBanner.show(c, this);
      if (!nm.areNotificationsEnabled()) return;
      String channel = CHANNEL;
      if (banner) {
        channel = "habit_copies";
        nm.createNotificationChannel(
            new NotificationChannel(
                channel, "Quiet copies of habit banners", NotificationManager.IMPORTANCE_LOW));
      }
      Intent i = new Intent(c, Home.class).setAction(OPEN).putExtra("habit", id);
      PendingIntent tap = PendingIntent.getActivity(c, id, i, PendingIntent.FLAG_IMMUTABLE);
      nm.notify(
          CHANNEL,
          id,
          new Notification.Builder(c, channel)
              .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
              .setContentTitle(name)
              .setContentText(
                  state.equals("review")
                      ? "Did you finish? Mark done or pick a return time."
                      : "Time to start. Tap to open or reschedule.")
              .setVisibility(Notification.VISIBILITY_PRIVATE)
              .setContentIntent(tap)
              .setAutoCancel(true)
              .build());
    }

    void complete(Context c) {
      LocalDate today = LocalDate.now();
      SharedPreferences p = prefs(c);
      SharedPreferences.Editor e =
          p.edit()
              .putInt("done" + today, p.getInt("done" + today, 0) + 1)
              .putString("last" + id, today.toString());
      for (String k : p.getAll().keySet())
        if (k.startsWith("done") && k.substring(4).compareTo(today.minusDays(27).toString()) < 0)
          e.remove(k);
      e.apply();
      save(c, next(today.atTime(LocalTime.MAX)));
    }
  }

  static List<Item> list(Context c) {
    SharedPreferences p = prefs(c);
    List<Item> items = new ArrayList<>();
    for (String k : p.getAll().keySet())
      if (k.startsWith("key")) items.add(new Item(p, Integer.parseInt(k.substring(3))));
    items.sort(Comparator.comparing(a -> a.due));
    return items;
  }

  public void onReceive(Context c, Intent i) {
    int id = i.getIntExtra("habit", 0);
    for (Item a : list(c))
      if (id == 0 || a.id == id) {
        if (!a.due.isAfter(LocalDateTime.now()) && !a.state.equals("using")) {
          LocalDateTime now = LocalDateTime.now();
          if (a.occurs(now.toLocalDate())
              && !now.toLocalTime().isBefore(a.time)
              && a.due.toLocalDate().isBefore(now.toLocalDate())) {
            a.due = now.toLocalDate().atTime(a.time);
            prefs(c).edit().putString("due" + a.id, a.due.toString()).apply();
          }
          a.notifyUser(c, id != 0);
        }
        a.arm(c);
      }
  }

  static void foreground(Context c, String pkg, long at) {
    if (pkg == null
        || pkg.isEmpty()
        || pkg.equals("android")
        || pkg.startsWith("com.android.systemui")
        || pkg.contains("permissioncontroller")) return;
    SharedPreferences p = prefs(c);
    if (!p.contains("counter")) return;
    boolean selected = false;
    for (Item a : list(c)) {
      if (at < p.getLong("start" + a.id, 0)) continue;
      boolean same = a.key.startsWith(pkg + "/");
      if (same && !selected && !a.due.isAfter(LocalDateTime.now())) {
        selected = true;
        if (a.state.equals("using")) continue;
        p.edit().putString("state" + a.id, "using").putLong("start" + a.id, at).apply();
        c.getSystemService(NotificationManager.class).cancel(CHANNEL, a.id);
        continue;
      }
      if (!same && a.state.equals("using")) {
        a.state = "review";
        p.edit().putString("state" + a.id, a.state).putLong("start" + a.id, at).apply();
        if (!pkg.equals(c.getPackageName())) a.notifyUser(c);
      }
    }
  }

  static void resume(Home h) {
    foreground(h, h.getPackageName(), System.currentTimeMillis());
    int id = h.habitRequest;
    h.habitRequest = 0;
    for (Item a : list(h)) {
      if (id == a.id
          || (id == 0 && a.state.equals("review") && (h.dialog == null || !h.dialog.isShowing()))) {
        detail(h, a);
        return;
      }
    }
  }

  static void pick(Home h, Consumer<String> select) {
    List<String> keys = new ArrayList<>(), names = new ArrayList<>();
    for (String k : h.apps.keySet())
      if (h.visible(k) && !h.site(k) && !h.websites.containsKey(k) && !h.safe.contains(h.pkg(k)))
        keys.add(k);
    keys.sort(Comparator.comparing(h::drawerName, String.CASE_INSENSITIVE_ORDER));
    for (String k : keys) names.add(h.drawerName(k));
    h.choose("Choose an app", names, i -> select.accept(keys.get(i)));
  }

  static String date(LocalDate d) {
    return d.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()));
  }

  static String when(Home h, Item a) {
    return (a.due.toLocalDate().equals(LocalDate.now()) ? "Today" : date(a.due.toLocalDate()))
        + "  ·  "
        + h.pretty(a.due.toLocalTime());
  }

  static void show(Home h) {
    LinearLayout b = h.panel("Habits");
    LocalDate today = LocalDate.now();
    int done = prefs(h).getInt("done" + today, 0), total = done;
    List<Item> all = list(h);
    for (Item a : all) if (!a.due.toLocalDate().isAfter(today)) total++;
    h.txt(b, date(today) + "     " + done + " of " + total + " done", 16, h.accent);
    Analytics.bar(h, b, done, total);
    if (all.isEmpty())
      h.txt(
          b,
          "Choose an app and the days you want to use it. Check in when you leave.",
          16,
          h.muted);
    for (Item a : all) {
      boolean due = !a.due.isAfter(LocalDateTime.now());
      boolean finished = today.toString().equals(prefs(h).getString("last" + a.id, ""));
      h.button(
              b,
              (due ? "●   " : finished ? "✓   " : "○   ") + a.name + "\n      " + when(h, a),
              17,
              due ? h.accent : h.ink,
              () -> detail(h, a))
          .setPadding(0, h.dp(14), 0, h.dp(14));
    }
    h.primary(h.tile(b, "＋  Add habit", () -> pick(h, k -> edit(h, new Item(k, h.label(k))))));
    if (!h.getSystemService(NotificationManager.class).areNotificationsEnabled())
      h.tile(
          b,
          "Allow notifications",
          () ->
              h.requestPermissions(
                  new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 307));
    h.tile(b, "Habit banners  ·  " + h.state(HabitBanner.OPTION), () -> HabitBanner.settings(h));
    h.button(b, "Notifications & precise reminders", 15, h.muted, h::timerSettings);
    h.button(b, "Analytics", 16, h.accent, () -> Analytics.show(h));
    h.present(b);
  }

  static void clock(Home h, LocalTime t, Consumer<LocalTime> ok) {
    new TimePickerDialog(
            h,
            (v, hour, min) -> ok.accept(LocalTime.of(hour, min)),
            t.getHour(),
            t.getMinute(),
            DateFormat.is24HourFormat(h))
        .show();
  }

  static void edit(Home h, Item a) {
    LinearLayout b = h.panel(a.id == 0 ? "New habit" : "Edit habit");
    h.tile(
        b,
        a.name,
        () ->
            h.ask(
                "Habit name",
                a.name,
                48,
                s -> {
                  if (!s.isEmpty()) a.name = s;
                  edit(h, a);
                }));
    h.tile(
        b,
        "App  ·  " + (h.visible(a.key) ? h.label(a.key) : "Choose again"),
        () ->
            pick(
                h,
                k -> {
                  a.key = k;
                  edit(h, a);
                }));
    h.tile(
            b,
            h.pretty(a.time),
            () ->
                clock(
                    h,
                    a.time,
                    t -> {
                      a.time = t;
                      edit(h, a);
                    }))
        .setTextSize(30);
    h.txt(b, "Repeat on", 15, h.muted);
    LinearLayout row = h.box(true);
    b.addView(row);
    for (int i = 0; i < 7; i++) {
      int bit = 1 << i;
      String day =
          DayOfWeek.of(i + 1).getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault());
      TextView t =
          h.button(
              row,
              day.substring(0, 1),
              16,
              h.ink,
              () -> {
                a.days ^= bit;
                edit(h, a);
              });
      t.setContentDescription(day);
      t.setSelected((a.days & bit) != 0);
      if (t.isSelected()) h.primary(t);
    }
    h.button(
        b,
        "Every day",
        15,
        h.accent,
        () -> {
          a.days = 127;
          edit(h, a);
        });
    if (a.days != 0)
      h.txt(b, "Next  ·  " + date(a.next(LocalDateTime.now()).toLocalDate()), 15, h.muted);
    h.primary(
        h.tile(
            b,
            "Save schedule",
            () -> {
              if (a.days == 0 || !h.visible(a.key)) {
                h.toast("Choose an app and at least one day");
                return;
              }
              a.save(h, a.next(LocalDateTime.now()));
              h.show(false);
              show(h);
            }));
    if (a.id != 0)
      h.button(
          b,
          "Delete habit",
          15,
          h.muted,
          () ->
              h.menu(
                  "Delete this habit?",
                  "Delete",
                  () -> {
                    a.delete(h);
                    h.show(false);
                    show(h);
                  }));
    h.present(b);
  }

  static void detail(Home h, Item a) {
    boolean check = a.state.equals("review");
    LinearLayout b = h.panel(a.name);
    if (check) {
      b.addView(
          new View(h) {
            protected void onDraw(Canvas c) {
              float w = getWidth(), y = getHeight() * .75f, r = getHeight() * .32f;
              Paint p = new Paint(1);
              p.setColor(h.accent);
              c.drawArc(w * .4f - r, y - r, w * .4f + r, y + r, 180, 180, true, p);
              p.setStyle(Paint.Style.STROKE);
              p.setStrokeWidth(h.dp(1));
              for (int j = 1; j <= 5; j++) {
                double u = j * Math.PI / 6;
                float x = (float) Math.cos(u), z = (float) Math.sin(u);
                c.drawLine(
                    w * .4f + x * r * 1.23f,
                    y - z * r * 1.23f,
                    w * .4f + x * r * 1.55f,
                    y - z * r * 1.55f,
                    p);
              }
              p.setColor(h.muted);
              Path path = new Path();
              path.moveTo(0, y + r * .4f);
              path.quadTo(w * .3f, y - r * .5f, w * .65f, y + r * .45f);
              path.moveTo(w * .5f, y + r * .7f);
              path.quadTo(w * .85f, y - r * .35f, w, y);
              c.drawPath(path, p);
            }
          },
          -1,
          h.dp(110));
      h.txt(b, "Did you finish?", 25, h.ink);
    }
    h.txt(
        b,
        (h.visible(a.key) ? h.label(a.key) : "App unavailable") + "  ·  " + when(h, a),
        16,
        h.muted);
    if (!check && h.visible(a.key) && !a.due.isAfter(LocalDateTime.now()))
      h.primary(
          h.tile(
              b,
              "Open app",
              () -> {
                h.close();
                h.open(a.key);
              }));
    if (!a.due.toLocalDate().isAfter(LocalDate.now())) {
      TextView done =
          h.tile(
              b,
              "Mark done",
              () -> {
                a.complete(h);
                h.close();
                h.show(false);
                h.toast("Done for today");
              });
      if (check) h.primary(done);
    }
    h.tile(
        b,
        "Come back later",
        () -> later(h, a, LocalDateTime.now().plusMinutes(30).withSecond(0).withNano(0)));
    h.button(b, "Edit schedule", 16, h.accent, () -> edit(h, a));
    h.present(b);
  }

  static void later(Home h, Item a, LocalDateTime t) {
    LinearLayout b = h.panel("Come back later");
    h.txt(b, a.name + "  ·  Repeats pause until you return", 15, h.muted);
    h.tile(
            b,
            h.pretty(t.toLocalTime()),
            () -> clock(h, t.toLocalTime(), v -> later(h, a, t.with(v))))
        .setTextSize(30);
    LinearLayout row = h.box(true);
    b.addView(row);
    for (int n : new int[] {0, 1, 7}) {
      LocalDate d = LocalDate.now().plusDays(n);
      TextView tab =
          h.button(
              row,
              n == 0 ? "Today" : n == 1 ? "Tomorrow" : "Next week",
              13,
              h.ink,
              () -> later(h, a, d.atTime(t.toLocalTime())));
      if (t.toLocalDate().equals(d)) h.primary(tab);
    }
    h.tile(
        b,
        date(t.toLocalDate()) + "  ·  Calendar",
        () -> {
          DatePickerDialog picker =
              new DatePickerDialog(
                  h,
                  (v, y, m, d) -> later(h, a, LocalDate.of(y, m + 1, d).atTime(t.toLocalTime())),
                  t.getYear(),
                  t.getMonthValue() - 1,
                  t.getDayOfMonth());
          picker.getDatePicker().setMinDate(System.currentTimeMillis());
          picker.show();
        });
    h.primary(
        h.tile(
            b,
            "Remind me",
            () -> {
              if (!t.isAfter(LocalDateTime.now())) {
                h.toast("Choose a future time");
                return;
              }
              a.save(h, t);
              h.close();
              h.show(false);
              h.toast(when(h, a));
            }));
    h.present(b);
    h.dialog.setOnCancelListener(d -> detail(h, a));
  }
}
