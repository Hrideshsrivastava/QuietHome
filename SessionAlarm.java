package app.quiethome.launcher;

import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import java.time.LocalDate;

public final class SessionAlarm extends BroadcastReceiver {
  static final int ID = 306;
  static final String CHANNEL = "sessions", OPEN = "app.quiethome.launcher.SESSION";

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("home", 0);
  }

  static String boot(Context c) {
    return "" + Settings.Global.getInt(c.getContentResolver(), "boot_count", -1);
  }

  static String key(Context c) {
    SharedPreferences p = prefs(c);
    if (!boot(c).equals(p.getString("timerBoot", ""))
        || !LocalDate.now().toString().equals(p.getString("timerDay", ""))) return "";
    return p.getString("timerKey", "");
  }

  static long left(Context c) {
    return Long.parseLong(prefs(c).getString("timerUntil", "0")) - SystemClock.elapsedRealtime();
  }

  static PendingIntent alarm(Context c) {
    return PendingIntent.getBroadcast(
        c, ID, new Intent(c, SessionAlarm.class), PendingIntent.FLAG_IMMUTABLE);
  }

  static void clear(Context c) {
    c.getSystemService(AlarmManager.class).cancel(alarm(c));
    c.getSystemService(NotificationManager.class).cancel(ID);
    prefs(c)
        .edit()
        .remove("timerKey")
        .remove("timerBoot")
        .remove("timerDay")
        .remove("timerUntil")
        .apply();
  }

  static void start(Context c, String k, long ms) {
    clear(c);
    long end = SystemClock.elapsedRealtime() + ms;
    prefs(c)
        .edit()
        .putString("timerKey", k)
        .putString("timerUntil", "" + end)
        .putString("timerBoot", boot(c))
        .putString("timerDay", LocalDate.now().toString())
        .apply();
    AlarmManager am = c.getSystemService(AlarmManager.class);
    boolean scheduled = false;
    if (am.canScheduleExactAlarms())
      try {
        am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, end, alarm(c));
        scheduled = true;
      } catch (SecurityException ignored) {
      }
    if (!scheduled) am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, end, alarm(c));
    post(c, false);
  }

  static void post(Context c, boolean expired) {
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    if (!nm.areNotificationsEnabled()) return;
    String channel = expired ? CHANNEL : "countdown";
    nm.createNotificationChannel(
        new NotificationChannel(
            channel,
            expired ? "Time is up" : "Session countdown",
            expired ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW));
    PendingIntent tap =
        PendingIntent.getActivity(
            c,
            ID,
            new Intent(c, Home.class).setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE);
    Notification.Builder b =
        new Notification.Builder(c, channel)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(tap)
            .setContentTitle(expired ? "Time is up" : "Quiet Home timer")
            .setContentText(
                expired ? "Tap to leave, block or add time" : "Tap to manage this session")
            .setCategory(Notification.CATEGORY_REMINDER);
    if (!expired)
      b.setWhen(System.currentTimeMillis() + Math.max(0, left(c)))
          .setUsesChronometer(true)
          .setChronometerCountDown(true)
          .setTimeoutAfter(Math.max(1, left(c)));
    try {
      nm.notify(ID, b.build());
    } catch (SecurityException ignored) {
    }
  }

  public void onReceive(Context c, Intent intent) {
    if (key(c).isEmpty()
        || !c.getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_HOME)) {
      clear(c);
      return;
    }
    if (left(c) <= 0) {
      c.getSystemService(NotificationManager.class).cancel(ID);
      post(c, true);
    }
  }
}
