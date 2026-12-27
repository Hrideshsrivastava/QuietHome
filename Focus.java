package app.quiethome.launcher;

import static app.quiethome.launcher.Schedule.Gate;

import android.accessibilityservice.AccessibilityService;
import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import java.time.*;

/** Package transitions only. No node access, inspection of URLs or stored event history. */
public final class Focus extends AccessibilityService {
  static Focus service;

  static boolean ready() {
    return service != null && service.enabled();
  }

  static SharedPreferences data(Context c) {
    return c.getSharedPreferences("focus", 0);
  }

  static void clear(Context c) {
    if (service != null) service.leave();
    data(c).edit().clear().apply();
  }

  static void home() {
    if (service != null) {
      service.once = "";
      service.sleeping = "";
      service.leave();
    }
  }

  String once = "";
  long until;

  static void allowOnce(String id) {
    if (!ready()) return;
    service.once = id;
    service.until = SystemClock.elapsedRealtime() + 5000;
  }

  final Handler h = new Handler(Looper.getMainLooper());
  SharedPreferences p, d;
  String app = "", sleeping = "";
  long last, remaining, used, override, saved, cool;
  LocalDate day;
  View sheet;
  Gate shown;
  final Runnable tick = this::update;
  final BroadcastReceiver screen =
      new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
          if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
            if (!app.isEmpty()) sleeping = app;
            leave();
          } else if (!sleeping.isEmpty()) {
            String resume = sleeping;
            sleeping = "";
            enter(resume);
          }
        }
      };
  boolean registered;

  protected void onServiceConnected() {
    p = SessionAlarm.prefs(this);
    if (Compatibility.selected(p)) {
      disableSelf();
      return;
    }
    d = data(this);
    service = this;
    if (!registered) {
      IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
      f.addAction(Intent.ACTION_USER_PRESENT);
      registerReceiver(screen, f, RECEIVER_NOT_EXPORTED);
      registered = true;
    }
  }

  public void onInterrupt() {
    leave();
  }

  public boolean onUnbind(Intent i) {
    shutdown();
    return super.onUnbind(i);
  }

  public void onDestroy() {
    shutdown();
    super.onDestroy();
  }

  void shutdown() {
    leave();
    if (registered) unregisterReceiver(screen);
    registered = false;
    if (service == this) service = null;
  }

  String get(String key) {
    return p.getString(key, "");
  }

  boolean on(String key) {
    return get(key).equals("1");
  }

  long num(String key) {
    return Long.parseLong("0" + get(key));
  }

  boolean enabled() {
    return !Compatibility.selected(p)
        && on("strict")
        && on("active")
        && !future("pause")
        && getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_HOME);
  }

  boolean future(String key) {
    if (get(key).equals("" + Long.MAX_VALUE)) return true;
    return get("boot" + key).equals(SessionAlarm.boot(this))
        ? num("elapsed" + key) > SystemClock.elapsedRealtime()
        : num(key) > System.currentTimeMillis();
  }

  boolean timed(String id) {
    return Schedule.askDuration(get("timed" + id), num("delay" + id));
  }

  boolean blocked(String id) {
    if (future("block" + id)) return true;
    if (!on("skip" + id))
      for (String s : get("weekly" + id).split("\n"))
        if (!s.isEmpty() && Schedule.inside(s, LocalDateTime.now())) return true;
    return false;
  }

  public void onAccessibilityEvent(AccessibilityEvent event) {
    if (p == null
        || !on("strict")
        || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        || event.getPackageName() == null) return;
    String id = event.getPackageName().toString();
    if (id.equals(getPackageName())) return; // Home explicitly pauses us. Ignore our own overlay.
    if (!getSystemService(PowerManager.class).isInteractive()
        || getSystemService(KeyguardManager.class).isKeyguardLocked()) return;
    sleeping = "";
    if (enabled()) Habits.foreground(this, id, System.currentTimeMillis());
    enter(id);
  }

  void enter(String id) {
    if (app.equals(id)) return;
    leave();
    if (id.equals(getPackageName())
        || id.equals("android")
        || id.startsWith("com.android.systemui")
        || id.contains("permissioncontroller")
        || id.equals("com.android.settings")
        || !p.getStringSet("eligible", java.util.Collections.emptySet()).contains(id)
        || on("essential" + id)
        || !enabled()) return;
    if (!timed(id)
        && !(on("allUsage")
            && p.getStringSet("visiblePackages", java.util.Collections.emptySet()).contains(id))
        && num("budget" + id) == 0
        && !future("block" + id)
        && get("weekly" + id).isEmpty()) return;
    app = id;
    day = LocalDate.now();
    used = day.toString().equals(d.getString("day" + id, "")) ? d.getLong("used" + id, 0) : 0;
    remaining = d.getLong("left" + id, -1);
    cool = d.getLong("cool" + id, 0);
    override = once.equals(id) && SystemClock.elapsedRealtime() < until ? 300000L : 0;
    once = "";
    last = saved = SystemClock.elapsedRealtime();
    update();
  }

  void charge() {
    long now = SystemClock.elapsedRealtime(), elapsed = now - last;
    last = now;
    if (sheet == null) {
      used += elapsed;
      if (override > 0) override = Schedule.debit(override, elapsed);
      else if (timed(app) && remaining > 0) {
        remaining = Schedule.debit(remaining, elapsed);
        if (remaining == 0) cool = System.currentTimeMillis() + num("cooldown" + app) * 60000;
      }
    }
    LocalDate today = LocalDate.now();
    if (!today.equals(day)) {
      day = today;
      used = 0;
    }
  }

  void save() {
    saved = last;
    Analytics.archive(d, app, day);
    d.edit()
        .putLong("left" + app, remaining)
        .putLong("used" + app, used)
        .putString("day" + app, day.toString())
        .putLong("cool" + app, cool)
        .apply();
  }

  void leave() {
    h.removeCallbacks(tick);
    if (!app.isEmpty()) {
      charge();
      save();
    }
    app = "";
    hide();
  }

  void hide() {
    if (sheet != null) getSystemService(WindowManager.class).removeViewImmediate(sheet);
    sheet = null;
    shown = null;
  }

  void update() {
    h.removeCallbacks(tick);
    if (app.isEmpty()) return;
    if (!enabled() || on("essential" + app)) {
      leave();
      return;
    }
    if (!getSystemService(PowerManager.class).isInteractive()
        || getSystemService(KeyguardManager.class).isKeyguardLocked()) {
      sleeping = app;
      leave();
      return;
    }
    charge();
    long budget = num("budget" + app) * 60000;
    boolean cooling = cool > System.currentTimeMillis();
    Gate g = Schedule.gate(timed(app), remaining, blocked(app) || cooling, budget, used, override);
    boolean prompt = g == Gate.CHOOSE || g == Gate.EXPIRED || g == Gate.BLOCK || g == Gate.BUDGET;
    if (!prompt) hide();
    else if (shown != g) {
      hide();
      save();
      showGate(g, cooling);
    }
    if (last - saved >= 5000) save();
    long delay = 1000;
    if (!prompt) {
      if (g == Gate.RUN) delay = Math.min(delay, remaining);
      if (g == Gate.OVERRIDE) delay = Math.min(delay, override);
      else if (budget > 0) delay = Math.min(delay, budget - used);
    }
    h.postDelayed(tick, delay);
  }

  void grant(int minutes, boolean once) {
    if (once) override = minutes * 60000L;
    else remaining = minutes * 60000L;
    last = SystemClock.elapsedRealtime();
    save();
    hide();
    update();
  }

  int dp(int v) {
    return Math.round(v * getResources().getDisplayMetrics().density);
  }

  TextView row(LinearLayout b, String text, int size, int color, Runnable action) {
    TextView v = new TextView(this);
    v.setText(text);
    v.setTextSize(size);
    v.setTextColor(color);
    v.setGravity(Gravity.CENTER);
    v.setMinHeight(dp(action == null ? 36 : 52));
    v.setPadding(dp(8), dp(6), dp(8), dp(6));
    if (action != null) {
      v.setOnClickListener(x -> action.run());
      v.setFocusable(true);
      android.graphics.drawable.GradientDrawable fill =
          new android.graphics.drawable.GradientDrawable();
      fill.setCornerRadius(dp(20));
      fill.setColor(b.getOrientation() == LinearLayout.HORIZONTAL ? 0xff26292b : 0x00ffffff);
      v.setBackground(
          new android.graphics.drawable.RippleDrawable(
              android.content.res.ColorStateList.valueOf(0x30ffffff), fill, null));
    }
    if (b.getOrientation() == LinearLayout.HORIZONTAL) {
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
      params.setMargins(dp(2), dp(8), dp(2), dp(8));
      b.addView(v, params);
    } else b.addView(v, -1, -2);
    return v;
  }

  void showGate(Gate g, boolean cooling) {
    shown = g;
    int accent = Scene.mix(p.getInt("focusAccent", 0xffffb080), Color.WHITE, .35f);
    FrameLayout frame = new FrameLayout(this);
    frame.setBackgroundColor(0xf50d0f10);
    ScrollView sc = new ScrollView(this);
    frame.addView(sc, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
    LinearLayout b = new LinearLayout(this);
    b.setOrientation(LinearLayout.VERTICAL);
    b.setPadding(dp(24), dp(36), dp(24), dp(36));
    sc.addView(b);
    String name = app;
    try {
      name =
          getPackageManager()
              .getApplicationLabel(getPackageManager().getApplicationInfo(app, 0))
              .toString();
    } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
    }
    row(b, "Quiet Home  ·  " + name, 16, accent, null);
    String title =
        g == Gate.BLOCK
            ? (cooling ? "Cooling down" : "App blocked")
            : g == Gate.BUDGET
                ? "Daily limit reached"
                : g == Gate.EXPIRED ? "Time is up" : "How long do you need?";
    row(b, title, 29, Color.WHITE, null).setTypeface(Typeface.create("sans-serif-light", 0));
    if (cooling && g == Gate.BLOCK)
      row(
          b,
          "Try again at "
              + android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date(cool)),
          15,
          Color.LTGRAY,
          null);
    if (g == Gate.CHOOSE) {
      row(b, "Minutes in this app", 15, Color.LTGRAY, null);
      LinearLayout times = new LinearLayout(this);
      b.addView(times);
      for (int n : new int[] {1, 5, 10, 15, 30})
        row(times, "" + n, 19, accent, () -> grant(n, false));
    }
    row(
        b,
        "Leave app",
        20,
        Color.WHITE,
        () -> {
          if (remaining == 0) remaining = -1;
          if (performGlobalAction(GLOBAL_ACTION_HOME)) leave();
        });
    if (g == Gate.EXPIRED)
      row(
          b,
          "Block for 30 minutes",
          17,
          accent,
          () -> {
            p.edit()
                .putString("bootblock" + app, "")
                .putString("block" + app, "" + (System.currentTimeMillis() + 1800000))
                .apply();
            remaining = -1;
            if (performGlobalAction(GLOBAL_ACTION_HOME)) leave();
            else update();
          });
    LinearLayout extra = new LinearLayout(this);
    extra.setOrientation(LinearLayout.VERTICAL);
    extra.setVisibility(View.GONE);
    TextView more = row(b, "More options  ▾", 15, Color.LTGRAY, () -> {});
    more.setOnClickListener(
        v -> {
          boolean open = extra.getVisibility() != View.VISIBLE;
          extra.setVisibility(open ? View.VISIBLE : View.GONE);
          more.setText(open ? "Less  ▴" : "More options  ▾");
          if (open) sc.post(() -> sc.fullScroll(View.FOCUS_DOWN));
        });
    b.addView(extra);
    if (g == Gate.EXPIRED || g == Gate.CHOOSE) {
      LinearLayout times = new LinearLayout(this);
      extra.addView(times);
      for (int n : g == Gate.EXPIRED ? new int[] {1, 5, 10} : new int[] {45, 60, 90})
        row(times, (g == Gate.EXPIRED ? "+" : "") + n + " min", 16, accent, () -> grant(n, false));
      if (g == Gate.EXPIRED && on("friction")) {
        times.setVisibility(View.GONE);
        TextView wait = row(extra, "Wait 15 seconds to extend", 15, Color.LTGRAY, null);
        wait.postDelayed(
            () -> {
              times.setVisibility(View.VISIBLE);
              wait.setVisibility(View.GONE);
            },
            15000);
      }
    }
    row(extra, "Override once  ·  5 min", 16, Color.WHITE, () -> grant(5, true));
    WindowManager.LayoutParams w =
        new WindowManager.LayoutParams(
            -1,
            -1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT);
    w.setTitle("Quiet Home session");
    try {
      getSystemService(WindowManager.class).addView(frame, w);
      sheet = frame;
      if (!on("still") && android.animation.ValueAnimator.areAnimatorsEnabled()) {
        sc.setTranslationY(dp(16));
        sc.setAlpha(.45f);
        sc.animate().translationY(0).alpha(1).setDuration(180).start();
      }
    } catch (RuntimeException e) {
      shown = null;
    }
  }
}
