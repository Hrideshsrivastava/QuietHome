package app.quiethome.launcher;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.*;
import android.content.pm.PackageInstaller.*;
import android.widget.Toast;
import java.io.*;
import java.net.URL;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;

public class Updates extends JobService {
  static final String BASE = "https://github.com/Hrideshsrivastava/QuietHome";
  static final int JOB = 72, DAILY = 73;
  static final String OPEN = "app.quiethome.launcher.UPDATES";

  static void daily(Context c) {
    if (!enabled(c)
        || !c.getPackageManager().canRequestPackageInstalls()
        || c.getSystemService(KeyguardManager.class).isKeyguardLocked()) return;
    String today = java.time.LocalDate.now().toString();
    if (today.equals(prefs(c).getString("dailyCheck", ""))) return;
    JobScheduler js = c.getSystemService(JobScheduler.class);
    JobInfo job =
        new JobInfo.Builder(DAILY, new ComponentName(c, Updates.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build();
    if (js.schedule(job) == JobScheduler.RESULT_SUCCESS)
      prefs(c).edit().putString("dailyCheck", today).apply();
  }

  static void notifyUpdate(Context c) {
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    if (!nm.areNotificationsEnabled()) return;
    nm.createNotificationChannel(
        new NotificationChannel("updates", "App updates", NotificationManager.IMPORTANCE_DEFAULT));
    PendingIntent open =
        PendingIntent.getActivity(
            c, JOB, new Intent(c, Home.class).setAction(OPEN), PendingIntent.FLAG_IMMUTABLE);
    try {
      nm.notify(
          JOB,
          new Notification.Builder(c, "updates")
              .setContentIntent(open)
              .setAutoCancel(true)
              .setSmallIcon(android.R.drawable.stat_sys_download_done)
              .setContentTitle("Quiet Home update ready")
              .setContentText("Tap to review and install")
              .build());
    } catch (SecurityException ignored) {
    }
  }

  static final AtomicBoolean busy = new AtomicBoolean();

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("home", 0);
  }

  static boolean enabled(Context c) {
    return "1".equals(prefs(c).getString("autoUpdate", ""));
  }

  static void status(Context c, String msg) {
    prefs(c).edit().putString("updateStatus", msg).apply();
  }

  static PackageInfo installed(Context c) throws Exception {
    return c.getPackageManager()
        .getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
  }

  static String version(Context c) {
    try {
      return installed(c).versionName;
    } catch (Exception e) {
      return "";
    }
  }

  static void schedule(Context c) {
    JobScheduler js = c.getSystemService(JobScheduler.class);
    if (!enabled(c)) {
      if (js.getPendingJob(JOB) != null) js.cancel(JOB);
      if (js.getPendingJob(DAILY) != null) js.cancel(DAILY);
      c.getSystemService(NotificationManager.class).cancel(JOB);
      return;
    }
    daily(c);
    if (js.getPendingJob(JOB) == null) {
      JobInfo job =
          new JobInfo.Builder(JOB, new ComponentName(c, Updates.class))
              .setPeriodic(12 * 3600000L)
              .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
              .setRequiresBatteryNotLow(true)
              .build();
      if (js.schedule(job) == JobScheduler.RESULT_FAILURE) status(c, "Scheduling unavailable");
    }
  }

  volatile boolean stopped;

  public boolean onStartJob(JobParameters params) {
    if (!enabled(this) || busy.get()) return false;

    String last = prefs(this).getString("checkedAt", "0");
    long elapsed = System.currentTimeMillis() - Long.parseLong(last);
    if (elapsed >= 0 && elapsed < 3600000) return false;
    stopped = false;
    if (!enabled(this)
        || !getPackageManager().canRequestPackageInstalls()
        || !busy.compareAndSet(false, true)) return false;
    new Thread(
            () -> {
              try {
                check(this, null);
              } finally {
                busy.set(false);
                if (!stopped) jobFinished(params, false);
              }
            })
        .start();
    return true;
  }

  public boolean onStopJob(JobParameters params) {
    stopped = true;
    return false;
  }

  static void manual(Home h) {
    if (!h.getPackageManager().canRequestPackageInstalls()) {
      h.toast("Allow updates in Android first");
      return;
    }
    if (!busy.compareAndSet(false, true)) {
      h.toast("Already checking");
      return;
    }
    h.toast("Checking GitHub…");
    new Thread(
            () -> {
              try {
                check(h.getApplicationContext(), h);
              } finally {
                busy.set(false);
              }
            })
        .start();
  }

  static void download(String name, OutputStream dest, int limit) throws IOException {
    HttpsURLConnection conn =
        (HttpsURLConnection) new URL(BASE + "/releases/latest/download/" + name).openConnection();
    conn.setConnectTimeout(15000);
    conn.setReadTimeout(20000);
    try (InputStream in = conn.getInputStream()) {
      byte[] data = new byte[8192];
      int n;
      while ((n = in.read(data)) != -1) {
        limit -= n;
        if (limit < 0) throw new IOException();
        dest.write(data, 0, n);
      }
    } finally {
      conn.disconnect();
    }
  }

  static void report(Context c, Home h, String msg) {
    status(c, msg);
    if (h != null)
      h.runOnUiThread(
          () -> {
            if (h.live) h.toast(msg);
          });
  }

  static void check(Context c, Home h) {
    File file = new File(c.getCacheDir(), "candidate.apk");
    try {
      PackageInfo old = installed(c);
      status(c, "Checking GitHub…");
      ByteArrayOutputStream code = new ByteArrayOutputStream();
      download("version.txt", code, 24);
      long wanted = Long.parseLong(code.toString("UTF-8").trim());
      prefs(c)
          .edit()
          .putString("checkedAt", "" + System.currentTimeMillis())
          .putString("dailyCheck", java.time.LocalDate.now().toString())
          .apply();
      if (wanted <= old.getLongVersionCode()) {
        report(c, h, "Up to date");
        return;
      }
      status(c, "Downloading update…");
      try (FileOutputStream out = new FileOutputStream(file)) {
        download("QuietHome.apk", out, 32 * 1024 * 1024);
      }
      PackageManager pm = c.getPackageManager();
      PackageInfo next =
          pm.getPackageArchiveInfo(file.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
      if (next == null
          || !old.packageName.equals(next.packageName)
          || next.getLongVersionCode() != wanted
          || next.signingInfo == null
          || !Arrays.equals(
              old.signingInfo.getApkContentsSigners(), next.signingInfo.getApkContentsSigners())) {
        report(c, h, "Rejected update · identity or version mismatch");
        return;
      }
      if (h == null && (!enabled(c) || ((Updates) c).stopped)) return;
      PackageInstaller pi = pm.getPackageInstaller();
      SessionParams p = new SessionParams(SessionParams.MODE_FULL_INSTALL);
      p.setAppPackageName(old.packageName);
      p.setRequireUserAction(
          h == null ? SessionParams.USER_ACTION_NOT_REQUIRED : SessionParams.USER_ACTION_REQUIRED);
      int id = pi.createSession(p);
      try (Session session = pi.openSession(id)) {
        try (InputStream in = new FileInputStream(file);
            OutputStream out = session.openWrite("base.apk", 0, file.length())) {
          byte[] data = new byte[8192];
          int n;
          while ((n = in.read(data)) != -1) out.write(data, 0, n);
          session.fsync(out);
        }
        if (h == null && (!enabled(c) || ((Updates) c).stopped)) {
          session.abandon();
          return;
        }
        Intent result = new Intent(c, Result.class).setAction(h == null ? "automatic" : "manual");
        PendingIntent callback =
            PendingIntent.getBroadcast(
                c, id, result, PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        status(c, "Submitted to Android");
        session.commit(callback.getIntentSender());
      } catch (Exception e) {
        pi.abandonSession(id);
        throw e;
      }
    } catch (Exception e) {
      report(c, h, "Update unavailable · check connection or try later");
    } finally {
      file.delete();
    }
  }

  public static class Result extends BroadcastReceiver {
    public void onReceive(Context c, Intent i) {
      int code = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
      if (code == PackageInstaller.STATUS_PENDING_USER_ACTION) {
        if ("manual".equals(i.getAction())) {
          Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
          if (confirm != null)
            try {
              c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
              return;
            } catch (Exception ignored) {
            }
        }
        int id = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
        if (id >= 0)
          try {
            c.getPackageManager().getPackageInstaller().abandonSession(id);
          } catch (Exception ignored) {
          }
        status(c, "Confirmation needed · tap Check and install latest");
        notifyUpdate(c);
        Toast.makeText(c, "Quiet Home update ready in Settings → App updates", Toast.LENGTH_LONG)
            .show();
      } else
        status(
            c,
            code == PackageInstaller.STATUS_SUCCESS
                ? "Update installed"
                : "Installation canceled or failed");
    }
  }
}
