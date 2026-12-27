package app.quiethome.launcher;

import static android.app.usage.UsageEvents.Event;
import static app.quiethome.launcher.Schedule.Gate;

import android.app.*;
import android.app.role.RoleManager;
import android.app.usage.*;
import android.content.*;
import android.os.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

/** Visible, opt-in use of Usage Access. No Accessibility events, overlays or network calls. */
public final class Compatibility extends Service {
  static final int STATUS = 718, ALERT = 719;
  static final String OPEN = "app.quiethome.launcher.USAGE";
  static Compatibility running;

  static boolean granted(Context c) {
    return c.getSystemService(AppOpsManager.class)
            .unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName())
        == AppOpsManager.MODE_ALLOWED;
  }

  static boolean selected(SharedPreferences prefs) {
    return prefs.getString("mode", "compat").equals("compat");
  }

  static boolean ready(Context c) {
    SharedPreferences p = SessionAlarm.prefs(c);
    return selected(p)
        && p.getString("active", "").equals("1")
        && granted(c)
        && c.getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_HOME);
  }

  static void stop(Context c) {
    if (running != null) running.finishTracking();
    c.stopService(new Intent(c, Compatibility.class));
  }

  static void allowOnce(String id) {
    if (running != null) {
      running.pass = id;
      running.passUntil = SystemClock.elapsedRealtime() + 10000;
    }
  }

  SharedPreferences prefs, data;
  NotificationManager nm;
  final Handler main = new Handler(Looper.getMainLooper());
  final ExecutorService worker = Executors.newSingleThreadExecutor();
  long cursor, accounted, passUntil, override;
  String current = "", pass = "", lastAlert = "";
  boolean asleep, locked, stopped;
  final Runnable poll = this::read;

  public IBinder onBind(Intent intent) {
    return null;
  }

  public void onCreate() {
    super.onCreate();
    prefs = SessionAlarm.prefs(this);
    data = Focus.data(this);
    nm = getSystemService(NotificationManager.class);
    nm.createNotificationChannel(
        new NotificationChannel("usage", "Compatibility mode", NotificationManager.IMPORTANCE_LOW));
    nm.createNotificationChannel(
        new NotificationChannel("limits", "App limits", NotificationManager.IMPORTANCE_HIGH));
    cursor = accounted = System.currentTimeMillis();
    asleep = !getSystemService(PowerManager.class).isInteractive();
    locked = getSystemService(KeyguardManager.class).isKeyguardLocked();
  }

  public int onStartCommand(Intent intent, int flags, int startId) {
    startForeground(
        STATUS,
        new Notification.Builder(this, "usage")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .setContentTitle("Quiet Home · Compatibility mode")
            .setContentText("Foreground timers active · Tap to manage")
            .setContentIntent(open(""))
            .build());
    if (!ready(this) || stopped) {
      stopSelf();
      return START_NOT_STICKY;
    }
    if (running != this) {
      running = this;
      read();
    }
    if (intent != null) grant(intent.getStringExtra("id"), intent.getIntExtra("grant", 0));
    return START_NOT_STICKY;
  }

  void grant(String id, int minutes) {
    if (!current.equals(id)
        || !tracked()
        || lastAlert.isEmpty()
        || (minutes != 5 && minutes != 15)
        || future("pause")) return;
    advance(System.currentTimeMillis());
    Gate gate = limit(id);
    if ((gate != Gate.CHOOSE && gate != Gate.EXPIRED)
        || data.getLong("cool" + id, 0) > System.currentTimeMillis()) return;
    data.edit().putLong("left" + id, minutes * 60000L).apply();
    lastAlert = "";
    nm.cancel(ALERT);
  }

  void finishTracking() {
    stopped = true;
    main.removeCallbacks(poll);
    worker.shutdownNow();
    if (running == this) {
      running = null;
      nm.cancel(ALERT);
    }
  }

  public void onDestroy() {
    finishTracking();
    super.onDestroy();
  }

  PendingIntent open(String id) {
    return PendingIntent.getActivity(
        this,
        id.isEmpty() ? STATUS : ALERT,
        new Intent(this, Home.class)
            .setAction(OPEN)
            .putExtra("id", id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  String get(String key) {
    return prefs.getString(key, "");
  }

  long number(String key) {
    String s = get(key);
    return s.isEmpty() ? 0 : Long.parseLong(s);
  }

  boolean future(String key) {
    if (number(key) == Long.MAX_VALUE) return true;
    return get("boot" + key).equals(SessionAlarm.boot(this))
        ? number("elapsed" + key) > SystemClock.elapsedRealtime()
        : number(key) > System.currentTimeMillis();
  }

  boolean timed(String id) {
    return Schedule.askDuration(get("timed" + id), number("delay" + id));
  }

  void read() {
    if (stopped) return;
    if (!ready(this)) {
      finishTracking();
      stopSelf();
      return;
    }
    long until = System.currentTimeMillis();
    if (until < cursor || until - cursor > 60000) {
      // Never bill an unknown interval after a clock jump or suspended polling.
      change("");
      cursor = accounted = until;
      asleep = !getSystemService(PowerManager.class).isInteractive();
      locked = getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    long from = cursor;
    worker.execute(
        () -> {
          ArrayList<Event> batch = new ArrayList<>();
          try {
            UsageEvents events = getSystemService(UsageStatsManager.class).queryEvents(from, until);
            if (events != null)
              while (events.hasNextEvent()) {
                Event event = new Event();
                if (events.getNextEvent(event)) batch.add(event);
              }
          } catch (RuntimeException unavailable) {
            main.post(
                () -> {
                  if (!stopped) {
                    finishTracking();
                    stopSelf();
                  }
                });
            return;
          }
          main.post(
              () -> {
                if (stopped) return;
                if (!ready(this)) {
                  finishTracking();
                  stopSelf();
                  return;
                }
                cursor = until;
                if (future("pause")) {
                  change("");
                  accounted = until;
                } else {
                  for (Event e : batch)
                    event(e.getEventType(), e.getPackageName(), e.getTimeStamp());
                  advance(until);
                  notifyLimit();
                }
                main.postDelayed(poll, asleep ? 5000 : 2000);
              });
        });
  }

  void event(int kind, String id, long at) {
    advance(at);
    switch (kind) {
      case Event.ACTIVITY_RESUMED:
        change(id == null ? "" : id);
        break;
      case Event.ACTIVITY_PAUSED:
        if (current.equals(id)) change("");
        break;
      case Event.SCREEN_NON_INTERACTIVE:
        asleep = true;
        break;
      case Event.SCREEN_INTERACTIVE:
        asleep = false;
        break;
      case Event.KEYGUARD_SHOWN:
        locked = true;
        break;
      case Event.KEYGUARD_HIDDEN:
        locked = false;
        break;
    }
  }

  void change(String next) {
    if (next.equals(current)) return;
    if (!lastAlert.isEmpty()) nm.cancel(ALERT);
    lastAlert = "";
    current = next;
    override = pass.equals(next) && SystemClock.elapsedRealtime() < passUntil ? 300000 : 0;
    if (override > 0) pass = "";
  }

  boolean tracked() {
    String id = current;
    return !id.isEmpty()
        && !asleep
        && !locked
        && prefs.getStringSet("eligible", Collections.emptySet()).contains(id)
        && !get("essential" + id).equals("1")
        && (timed(id)
            || number("budget" + id) > 0
            || future("block" + id)
            || !get("weekly" + id).isEmpty());
  }

  long used(String id, String day) {
    return day.equals(data.getString("day" + id, "")) ? data.getLong("used" + id, 0) : 0;
  }

  void advance(long end) {
    if (end <= accounted) return;
    long begin = accounted;
    accounted = end;
    if (!tracked()) return;
    String id = current;
    ZoneId zone = ZoneId.systemDefault();
    LocalDate date = Instant.ofEpochMilli(end).atZone(zone).toLocalDate();
    long midnight = date.atStartOfDay(zone).toInstant().toEpochMilli();
    long total = used(id, date.toString()) + end - Math.max(begin, midnight);
    long ms = end - begin;
    long debit = Math.max(0, ms - override);
    override = Schedule.debit(override, ms);
    SharedPreferences.Editor edit =
        data.edit().putLong("used" + id, total).putString("day" + id, date.toString());
    long left = data.getLong("left" + id, -1);
    if (timed(id) && left > 0) {
      long remaining = Schedule.debit(left, debit);
      edit.putLong("left" + id, remaining);
      if (remaining == 0) edit.putLong("cool" + id, end + number("cooldown" + id) * 60000L);
    }
    edit.apply();
  }

  Gate limit(String id) {
    long left = data.getLong("left" + id, -1);
    boolean block = future("block" + id);
    if (!get("skip" + id).equals("1"))
      for (String s : get("weekly" + id).split("\n"))
        if (!s.isEmpty() && Schedule.inside(s, LocalDateTime.now())) block = true;
    return Schedule.gate(
        timed(id),
        left,
        block,
        number("budget" + id) * 60000,
        used(id, LocalDate.now().toString()),
        override);
  }

  void notifyLimit() {
    if (!tracked()) return;
    String id = current;
    Gate gate = limit(id);
    String message;
    switch (gate) {
      case CHOOSE:
        message = "Choose a session length";
        break;
      case EXPIRED:
        message = "Time is up";
        break;
      case BLOCK:
        message = "This app is blocked in Quiet Home";
        break;
      case BUDGET:
        message = "Daily limit reached";
        break;
      default:
        if (!lastAlert.isEmpty()) nm.cancel(ALERT);
        lastAlert = "";
        return;
    }
    if (message.equals(lastAlert) || !nm.areNotificationsEnabled()) return;
    lastAlert = message;
    Notification.Builder b =
        new Notification.Builder(this, "limits")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentTitle(message)
            .setContentText("Quiet Home · Tap to manage this session")
            .setContentIntent(open(id))
            .setAutoCancel(true);
    if (gate == Gate.CHOOSE
        || (gate == Gate.EXPIRED && data.getLong("cool" + id, 0) <= System.currentTimeMillis())) {
      for (int n : new int[] {5, 15}) {
        Intent action =
            new Intent(this, Compatibility.class).putExtra("grant", n).putExtra("id", id);
        PendingIntent pi =
            PendingIntent.getService(
                this, n, action, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(
            new Notification.Action.Builder(
                    (android.graphics.drawable.Icon) null, "+" + n + " min", pi)
                .build());
      }
    }
    nm.notify(ALERT, b.build());
  }
}
