package app.quiethome.launcher;

import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.text.Collator;
import java.time.*;
import java.util.*;
import java.util.function.*;

public class Home extends Activity {
  SharedPreferences p;
  LinearLayout root, body;
  AlertDialog dialog, gate;
  Map<String, String> apps = new LinkedHashMap<>();
  Set<String> safe = new HashSet<>();
  int bg, ink, accent, muted, align, size, gap;
  boolean drawer, held, live, inSettings, dashboard, analyticsTab, dashboardDetail;
  String selectedUsage = "";

  void openDashboard(boolean stats) {
    close();
    analyticsTab = stats;
    show(true, "Dashboard");
  }

  float x, y;
  int generation;
  String query = "";

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  String get(String k) {
    return p.getString(k, "");
  }

  boolean on(String k) {
    return get(k).equals("1");
  }

  void put(String k, String v) {
    p.edit().putString(k, v).apply();
  }

  void flip(String k) {
    put(k, on(k) ? "" : "1");
  }

  String state(String k) {
    return on(k) ? "On" : "Off";
  }

  long number(String k) {
    try {
      return Long.parseLong(get(k));
    } catch (Exception e) {
      return 0;
    }
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
  }

  LinearLayout box(boolean horizontal) {
    LinearLayout b = new LinearLayout(this);
    b.setOrientation(horizontal ? 0 : 1);
    b.setGravity(Gravity.CENTER_VERTICAL);
    return b;
  }

  void flex(LinearLayout b, View v) {
    boolean h = b.getOrientation() == 0;
    b.addView(v, new LinearLayout.LayoutParams(h ? 0 : -1, h ? -2 : 0, 1));
  }

  void style(TextView t, String s, int z, int c) {
    t.setText(s);
    t.setTextSize(z);
    t.setTextColor(c);
    t.setMinHeight(dp(48 + gap));
    t.setGravity(align | 16);
    t.setPadding(dp(6), 0, dp(6), 0);
    t.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf((accent & 0xffffff) | 0x38000000),
            null,
            new ColorDrawable(Color.WHITE)));
  }

  TextView button(LinearLayout b, String s, int z, int c, Runnable r) {
    TextView t = new TextView(this);
    style(t, s, z, c);
    t.setFocusable(true);
    t.setOnClickListener(v -> r.run());
    if (b.getOrientation() == 0) {
      t.setGravity(17);
      flex(b, t);
    } else b.addView(t);
    return t;
  }

  final Runnable accentTick = this::refreshAccent;

  void refreshAccent() {
    root.removeCallbacks(accentTick);
    if (!live || !on("weatherHue")) return;
    weather.refresh(false);
    if (!drawer
        && !tracking
        && pull == null
        && reveal == null
        && (dialog == null || !dialog.isShowing())
        && accent != weather.new Light().color()) show(false);
    root.removeCallbacks(accentTick);
    root.postDelayed(accentTick, 60000 - System.currentTimeMillis() % 60000);
  }

  void paintTheme() {
    boolean light =
        get("theme").equals("Paper")
            || (get("theme").equals("System")
                && (getResources().getConfiguration().uiMode & 48) == 16);
    bg = light ? 0xfff8f5ec : get("theme").equals("Black") ? Color.BLACK : 0xff0d0f10;
    ink = light ? 0xff20231f : 0xfff6f2e9;
    accent = on("weatherHue") ? weather.new Light().color() : colorAt(hue());
    if (p.getInt("focusAccent", 0) != accent) p.edit().putInt("focusAccent", accent).apply();
    root.removeCallbacks(accentTick);
    if (live && on("weatherHue")) root.post(accentTick);
    muted = light ? 0xff595d55 : 0xffadb3ae;
    align = on("right") ? Gravity.RIGHT : on("middle") ? 1 : Gravity.LEFT;
    size = on("large") ? 25 : 20;
    gap = on("airy") ? 10 : 0;
    root.setBackgroundColor(bg);
    getWindow().getInsetsController().setSystemBarsAppearance(light ? 24 : 0, 24);
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    p = getSharedPreferences("home", 0);
    if (!p.contains("mode")) {
      p.edit().putString("mode", "compat").putString("strict", "").apply();
      if (Focus.service != null) Focus.service.disableSelf();
    }
    readUsageRequest(getIntent());
    root = box(false);
    getWindow().setDecorFitsSystemWindows(false);
    root.setOnApplyWindowInsetsListener(
        (v, i) -> {
          Insets a =
              i.getInsets(
                  WindowInsets.Type.systemBars()
                      | WindowInsets.Type.ime()
                      | WindowInsets.Type.displayCutout());
          v.setPadding(a.left + dp(18), a.top + dp(10), a.right + dp(18), a.bottom + dp(10));
          return i;
        });
    stage = new FrameLayout(this);
    stage.addView(root);
    setContentView(stage);
    getOnBackInvokedDispatcher()
        .registerOnBackInvokedCallback(
            0,
            () -> {
              if (pull != null) {
                tracking = false;
                retract(true);
              } else if (reveal != null) clearReveal();
              else if (dashboardDetail) openDashboard(analyticsTab);
              else if (dashboard) show(true, "ReturnSettings");
              else if (inSettings) show(true, "ToApps");
              else if (drawer) show(false);
            });
    held = isHome();
    show(false);
    reviewSession = SessionAlarm.OPEN.equals(getIntent().getAction());
    requestPin(getIntent());
    if (Updates.OPEN.equals(getIntent().getAction())) updates();
    IntentFilter changes = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
    changes.addAction(Intent.ACTION_PACKAGE_REMOVED);
    changes.addAction(Intent.ACTION_PACKAGE_CHANGED);
    changes.addDataScheme("package");
    registerReceiver(events, changes, RECEIVER_NOT_EXPORTED);
    IntentFilter dates = new IntentFilter(Intent.ACTION_DATE_CHANGED);
    dates.addAction(Intent.ACTION_TIMEZONE_CHANGED);
    dates.addAction(Intent.ACTION_TIME_CHANGED);
    dates.addAction(Intent.ACTION_USER_PRESENT);
    dates.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
    dates.addAction(Intent.ACTION_BATTERY_CHANGED);
    registerReceiver(events, dates, RECEIVER_NOT_EXPORTED);
  }

  final BroadcastReceiver events =
      new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
          if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
            if (dial != null) dial.battery(i);
            return;
          }
          if (dial != null) dial.sync();
          if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) {
            Updates.daily(c);
            morning(false);
            return;
          }
          if (live) refresh();
        }
      };

  protected void onDestroy() {
    generation++;
    unregisterReceiver(events);
    super.onDestroy();
  }

  boolean isHome() {
    return getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_HOME);
  }

  void chooser() {
    RoleManager m = getSystemService(RoleManager.class);
    start(
        held
            ? new Intent(Settings.ACTION_HOME_SETTINGS)
            : m.createRequestRoleIntent(RoleManager.ROLE_HOME));
  }

  void start(Intent i) {
    try {
      startActivity(i);
    } catch (Exception e) {
      menu("Unavailable on this phone", "Close", () -> {});
    }
  }

  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    readUsageRequest(i);
    root.post(this::handleUsageRequest);
    root.post(
        () -> {
          if (live && !apps.isEmpty()) Habits.resume(this);
        });
    tracking = false;
    retract(false);
    clearReveal();
    launchSwipe = "";
    pendingSession = null;
    close();
    show(false);
    reviewSession = SessionAlarm.OPEN.equals(i.getAction());
    requestPin(i);
    if (Updates.OPEN.equals(i.getAction())) updates();
    root.post(this::checkTimer);
  }

  protected void onPause() {
    live = false;
    root.removeCallbacks(accentTick);
    tracking = false;
    retract(false);
    if (!dispatched) clearReveal();
    root.removeCallbacks(endCheck);
    if (gate != null) gate.dismiss();
    super.onPause();
  }

  protected void onResume() {
    super.onResume();
    Compatibility.homeVisible();
    Focus.home();
    clearReveal();
    Updates.schedule(this);
    live = true;
    refreshAccent();
    if (dial != null) dial.sync();
    held = isHome();
    if (!held && on("active")) put("active", "");
    if (held && !on("seen")) {
      put("seen", "1");
      put("active", "1");
      show(false);
    }
    syncUsage();
    if (!apps.isEmpty()) Habits.resume(this);
    if (returnFromOverlay) {
      returnFromOverlay = false;
      if (!Settings.canDrawOverlays(this)) put("overlay", "");
      root.post(
          () -> {
            if (live) overlaySettings();
          });
    }
    if (returnFromUsage) {
      returnFromUsage = false;
      show(false);
      root.postDelayed(
          () -> {
            if (live) compatibilitySettings();
          },
          350);
    }
    if (pendingSession != null) {
      String k = pendingSession;
      pendingSession = null;
      if (visible(k) && allowed(k)) duration(k);
    }
    checkTimer();
    refresh();
  }

  String webName(ResolveInfo r, PackageManager pm) {
    ActivityInfo a = r.activityInfo;
    String raw = r.loadLabel(pm).toString().trim();
    if (!a.packageName.startsWith("org.chromium.webapk.") && !a.packageName.contains(".webapk."))
      return raw;
    String title = a.applicationInfo.loadLabel(pm).toString().trim();
    if (!title.isEmpty()
        && !title.equals(a.packageName)
        && !title.equalsIgnoreCase("Chrome")
        && !title.equalsIgnoreCase("WebAPK")) return title;
    try {
      Bundle meta = pm.getApplicationInfo(a.packageName, PackageManager.GET_META_DATA).metaData;
      if (meta != null) {
        for (String key :
            new String[] {
              "org.chromium.webapk.shell_apk.name", "org.chromium.webapk.shell_apk.shortName"
            }) {
          String s = meta.getString(key);
          if (s != null && !s.trim().isEmpty()) return s.trim();
        }
        String url = meta.getString("org.chromium.webapk.shell_apk.startUrl");
        if (url != null && Uri.parse(url).getHost() != null) return Uri.parse(url).getHost();
      }
    } catch (Exception ignored) {
    }
    return raw.startsWith("org.chromium.webapk.") ? "Web app" : raw;
  }

  String shortcutKey(ShortcutInfo info) {
    return info.getPackage()
        + "/@"
        + android.util.Base64.encodeToString(
            info.getId().getBytes(java.nio.charset.StandardCharsets.UTF_8), 10);
  }

  Map<String, ShortcutInfo> websites = new HashMap<>();

  void requestPin(Intent i) {
    if (!LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT.equals(i.getAction()) || !isHome()) return;
    try {
      LauncherApps.PinItemRequest request =
          getSystemService(LauncherApps.class).getPinItemRequest(i);
      if (request == null || !request.isValid()) return;
      ShortcutInfo item = request.getShortcutInfo();
      if (item == null || !android.os.Process.myUserHandle().equals(item.getUserHandle())) return;
      String k = shortcutKey(item);
      menu(
          "Add " + item.getShortLabel() + " to Home?\n" + item.getPackage(),
          "Add to Home",
          () -> {
            try {
              if (!request.accept()) {
                toast("Shortcut expired");
                return;
              }
              ArrayList<String> a = pins();
              if (!a.contains(k)) a.add(k);
              save("pins", a);
              put("hidden" + k, "");
              apps.put(k, String.valueOf(item.getShortLabel()));
              websites.put(k, item);
              show(false);
              refresh();
            } catch (Exception ex) {
              toast("Unable to add shortcut");
            }
          });
    } catch (Exception ignored) {
      toast("Shortcut unavailable");
    }
  }

  void refresh() {
    boolean expired = !get("today").isEmpty() && !get("day").equals(LocalDate.now().toString());
    if (!get("today").isEmpty() && !get("day").equals(LocalDate.now().toString())) put("today", "");
    int id = ++generation;
    new Thread(
            () -> {
              PackageManager pm = getPackageManager();
              Map<String, String> found = new LinkedHashMap<>();
              Set<String> protect = new HashSet<>();
              protect.add(
                  getSystemService(android.telecom.TelecomManager.class) == null
                      ? null
                      : getSystemService(android.telecom.TelecomManager.class)
                          .getDefaultDialerPackage());
              for (String action :
                  new String[] {
                    Settings.ACTION_SETTINGS, AlarmClock.ACTION_SHOW_ALARMS, Intent.ACTION_DIAL
                  }) {
                for (ResolveInfo r : pm.queryIntentActivities(new Intent(action), 0))
                  protect.add(r.activityInfo.packageName);
              }
              for (ResolveInfo r :
                  pm.queryIntentActivities(
                      new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
                ActivityInfo a = r.activityInfo;
                if (a.packageName.equals(getPackageName()) || !a.exported) continue;
                String k = new ComponentName(a.packageName, a.name).flattenToString();
                found.put(k, webName(r, pm));
                if (a.packageName.contains("permissioncontroller")
                    || a.packageName.contains("deskclock")) protect.add(a.packageName);
              }
              try {
                for (LauncherActivityInfo entry :
                    getSystemService(LauncherApps.class)
                        .getActivityList(null, android.os.Process.myUserHandle())) {
                  ComponentName name = entry.getComponentName();
                  String key = name.flattenToString();
                  if (name.getPackageName().equals(getPackageName()) || found.containsKey(key))
                    continue;
                  if (!entry.getActivityInfo().exported || !entry.getActivityInfo().enabled)
                    continue;
                  if (name.getClassName().contains("AppDetailsActivity")) continue;
                  found.put(key, entry.getLabel().toString());
                }
              } catch (RuntimeException ignored) {
              }
              Map<String, ShortcutInfo> shortcuts = new HashMap<>();
              try {
                LauncherApps la = getSystemService(LauncherApps.class);
                if (la.hasShortcutHostPermission()) {
                  List<ShortcutInfo> pinned =
                      la.getShortcuts(
                          new LauncherApps.ShortcutQuery()
                              .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED),
                          android.os.Process.myUserHandle());
                  if (pinned != null)
                    for (ShortcutInfo item : pinned)
                      if (item.isEnabled()) {
                        String key = shortcutKey(item);
                        shortcuts.put(key, item);
                        CharSequence name = item.getShortLabel();
                        if (TextUtils.isEmpty(name)) name = item.getLongLabel();
                        found.put(key, TextUtils.isEmpty(name) ? "Web shortcut" : name.toString());
                      }
                }
              } catch (RuntimeException ignored) {
              }
              runOnUiThread(
                  () -> {
                    if (id != generation || isDestroyed()) return;
                    safe = protect;
                    websites = shortcuts;
                    for (String link : items("links"))
                      if (!get("url" + link).isEmpty()) found.put(link, get("title" + link));
                    restoreWebPins(found);
                    boolean changed = !apps.equals(found);
                    apps = found;
                    registerApps();
                    if (!live) return;
                    if (!drawer && (changed || expired)) show(false);
                    else if (dashboard && changed && !dashboardDetail) openDashboard(analyticsTab);
                    else if (drawer && !inSettings && !dashboard && changed) filter();
                    handleUsageRequest();
                    if (webRefresh) {
                      webRefresh = false;
                      addHome(true);
                    } else checkTimer();
                    Habits.resume(this);
                  });
            })
        .start();
  }

  boolean motion() {
    return !on("still") && android.animation.ValueAnimator.areAnimatorsEnabled();
  }

  Dial dial;
  final Weather weather = new Weather(this);
  long dawnStart = -10000;
  boolean tracking, canUp, canDown;
  String direction = "";

  FrameLayout pull;
  boolean finishingPage;
  Schedule.Edge origin;
  String target;

  void drag(float dx, float dy) {
    if (pull == null) {
      origin = Schedule.edge(direction, true);
      target = get(direction);
      boolean back = direction.equals("Back");
      boolean returning = direction.equals("ReturnSettings"),
          overview = direction.equals("Dashboard");
      boolean settings = direction.equals("Settings") || returning,
          toApps = direction.equals("ToApps");
      if (overview
          || back
          || settings
          || toApps
          || direction.equals("Drawer")
          || target.equals("Search")) {
        origin =
            (back || toApps || returning)
                ? Schedule.Edge.LEFT
                : (direction.equals("Drawer") || settings || overview)
                    ? Schedule.Edge.RIGHT
                    : origin;
        pull = new FrameLayout(this);
        pull.setBackgroundColor(bg);
        pull.setPadding(
            root.getPaddingLeft(),
            root.getPaddingTop(),
            root.getPaddingRight(),
            root.getPaddingBottom());
        LinearLayout page = box(false);
        pull.addView(page, -1, -1);
        if (overview) Dashboard.page(this, page, false);
        else if (settings) settingsPage(page);
        else if (back) homePage(page, false);
        else {
          query = "";
          catalog(page);
        }
      } else {
        if (origin == null || !valid(direction)) return;
        pull = appPanel(target);
      }
      stage.addView(pull, -1, -1);
    }
    float fraction = origin.remaining(dx, dy, stage.getWidth(), stage.getHeight());
    float tx = origin.x * stage.getWidth() * fraction, ty = origin.y * stage.getHeight() * fraction;
    pull.setTranslationX(tx);
    pull.setTranslationY(ty);
    // Keep the name centered in the portion already exposed.
    View content = pull.getChildAt(0);
    if (content instanceof TextView) {
      content.setTranslationX(-tx * .5f);
      content.setTranslationY(-ty * .5f);
      content.setAlpha(Math.min(1, (1 - fraction) * 4));
    }
    body.animate().cancel();
    body.setTranslationX(-origin.x * stage.getWidth() * (1 - fraction) * .16f);
    body.setTranslationY(-origin.y * stage.getHeight() * (1 - fraction) * .16f);
    body.setAlpha(1 - .22f * (1 - fraction));
  }

  void retract(boolean animate) {
    if (pull == null) return;
    FrameLayout panel = pull;
    pull = null;
    finishingPage = false;
    panel.animate().cancel();
    if (direction.equals("Back")) dial = null;
    if (animate && motion())
      panel
          .animate()
          .translationX(origin.x * stage.getWidth())
          .translationY(origin.y * stage.getHeight())
          .setDuration(160)
          .withEndAction(() -> stage.removeView(panel))
          .start();
    else stage.removeView(panel);
    settle();
  }

  void finishPage() {
    finishingPage = true;
    FrameLayout panel = pull;
    panel
        .animate()
        .translationX(0)
        .translationY(0)
        .setDuration(finishTime(panel))
        .setInterpolator(new android.view.animation.PathInterpolator(.2f, .65f, .25f, 1))
        .withEndAction(
            () -> {
              if (panel == pull) adoptPage(panel);
            })
        .start();
  }

  void adoptPage(FrameLayout panel) {
    finishingPage = false;
    pull = null;
    LinearLayout page = (LinearLayout) panel.getChildAt(0);
    panel.removeView(page);
    stage.removeView(panel);
    root.removeAllViews();
    body = page;
    flex(root, body);
    drawer = !direction.equals("Back");
    dashboardDetail = false;
    dashboard = direction.equals("Dashboard");
    if (dashboard) analyticsTab = false;
    inSettings = direction.equals("Settings") || direction.equals("ReturnSettings");
    if (inSettings || dashboard) {
      getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
    } else if (drawer) {
      dial = null;
      body.requestFocus();
      if (target.equals("Search") || on("keyboard")) focus();
    } else {
      query = "";
      getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
      if (dial != null) dial.sync();
    }
  }

  long finishTime(View panel) {
    float remaining =
        Math.max(
            Math.abs(panel.getTranslationX()) / Math.max(1, stage.getWidth()),
            Math.abs(panel.getTranslationY()) / Math.max(1, stage.getHeight()));
    return 70 + Math.round(120 * remaining);
  }

  public boolean dispatchTouchEvent(MotionEvent e) {
    if (reveal != null || finishingPage) return true;
    int a = e.getActionMasked();
    if (a == MotionEvent.ACTION_DOWN) {
      retract(false);
      tracking = true;
      x = e.getX();
      y = e.getY();
      direction = "";
      canUp = canDown = false;
      if (!drawer) {
        boolean base = y > root.getHeight() - root.getPaddingBottom() - dp(94);
        canUp = base || !scroll.canScrollVertically(1);
        canDown = base || !scroll.canScrollVertically(-1);
      }
    }
    if (a == MotionEvent.ACTION_CANCEL || a == MotionEvent.ACTION_POINTER_DOWN) {
      tracking = false;
      retract(true);
    }
    boolean release = a == MotionEvent.ACTION_UP;
    if (tracking && (release || a == MotionEvent.ACTION_MOVE)) {
      float dx = e.getX() - x, dy = e.getY() - y;
      float density = getResources().getDisplayMetrics().density;
      String key =
          release
              ? Schedule.swipe(dx / density, dy / density, drawer, canUp, canDown)
              : Schedule.gesture(dx / density, dy / density, drawer, canUp, canDown, 12);
      key =
          dashboard
              ? (key.equals("Back") ? "ReturnSettings" : "")
              : Schedule.settingsNavigation(key, inSettings);
      if (key.equals("Drawer") && valid("SwipeLeft")) key = "SwipeLeft";
      if (!key.isEmpty() && !key.equals("Drawer") && !key.equals("Back") && get(key).equals("None"))
        key = "";
      if (direction.isEmpty() && !key.isEmpty()) {
        direction = key;
        MotionEvent cancel = MotionEvent.obtain(e);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
      }
      if (release) tracking = false;
      if (!direction.isEmpty()) {
        if (motion()) drag(dx, dy);
        if (release) {
          if (direction.equals(key) && (pull == null || target.equals(get(key)))) {
            if (pull != null && pull.getChildAt(0) instanceof LinearLayout) {
              // The completion callback owns the panel until it becomes the active page.
              finishPage();
              return true;
            }
            if (key.equals("Dashboard")) openDashboard(false);
            else if (key.equals("Settings") || key.equals("ReturnSettings") || key.equals("ToApps"))
              show(true, key);
            else if (key.equals("Drawer") || key.equals("Back")) show(!drawer, key);
            else if (valid(key)) shortcut(key);
            else pickGesture(key);
          }
          // A delay, duration chooser or block can defer a launch.
          retract(true);
        }
        return true;
      }
    }
    boolean handled = super.dispatchTouchEvent(e);
    return handled || tracking;
  }

  void settle() {
    if (body != null)
      body.animate()
          .translationX(0)
          .translationY(0)
          .alpha(1)
          .setDuration(motion() ? 175 : 0)
          .start();
  }

  void morning(boolean preview) {
    if (drawer || dial == null || !live || !motion() || on("plain")) return;
    LocalDateTime t = LocalDateTime.now();
    String day = t.toLocalDate().toString();
    if (!preview) {
      if (dial.scene.night
          || !hasWindowFocus()
          || getSystemService(KeyguardManager.class).isKeyguardLocked()
          || t.getHour() < 4
          || t.getHour() >= 12
          || day.equals(get("dawn"))) return;
      put("dawn", day);
    }
    if (preview) dial.preview(0);
    dawnStart = now();
    dial.invalidate();
  }

  public void onWindowFocusChanged(boolean f) {
    super.onWindowFocusChanged(f);
    if (f && p != null) {
      if (dial != null) dial.sync();
      morning(false);
    }
  }

  class Dial extends View {
    Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    Scene scene = new Scene(accent, bg, ink);
    final boolean landscape = !on("plain");
    final boolean reduced = on("still");
    int battery = -1;
    long previewUntil, timeBase;
    int previewIndex = -1;
    boolean eco;
    final Runnable minuteTick = this::sync;

    void preview(int index) {
      previewIndex = index;
      previewUntil = now() + Sky.LOOP_MS;
      timeBase = SystemClock.uptimeMillis();
      sync();
    }

    void sync() {
      removeCallbacks(minuteTick);
      if (!landscape
          || !isAttachedToWindow()
          || !live
          || (drawer && (pull == null || !direction.equals("Back")))
          || !hasWindowFocus()) return;
      eco = getSystemService(PowerManager.class).isPowerSaveMode();
      int rise = 360, set = 1080, minute = Sky.minutes(LocalTime.now()), sky = weather.condition();
      boolean night = !Sky.daylight(minute, rise, set);
      long delay = 60000 - System.currentTimeMillis() % 60000;
      if (previewUntil > now()) {
        minute = new int[] {490, 840, 1320, 1350, 1060, 500, 960, 620, 1270, 1050}[previewIndex];
        sky = new int[] {0, 3, 3, 0, 4, 2, 5, 1, 1, 0}[previewIndex];
        night = !Sky.daylight(minute, rise, set);
        delay = Math.max(1, previewUntil - now());
      } else {
        previewIndex = -1;
        weather.refresh(false);
        Weather.Light light = weather.new Light();
        rise = light.rise;
        set = light.set;
        minute = light.minute;
        night = light.night;
      }
      int tone =
          previewIndex >= 0 && on("weatherHue")
              ? Sky.accent(sky, minute, rise, set, night, bg == 0xfff8f5ec)
              : accent;
      if (scene.accent != tone) scene = new Scene(tone, bg, ink);
      scene.configure(minute, rise, set, sky, night);
      postDelayed(minuteTick, delay);
      invalidate();
    }

    protected void onAttachedToWindow() {
      super.onAttachedToWindow();
      sync();
    }

    protected void onDetachedFromWindow() {
      removeCallbacks(minuteTick);
      super.onDetachedFromWindow();
    }

    Dial() {
      super(Home.this);
      setFocusable(true);
      setOnClickListener(v -> openClock());
      setOnLongClickListener(
          v -> {
            shortcuts();
            return true;
          });
    }

    void battery(Intent intent) {
      int n = intent == null ? -1 : intent.getIntExtra("level", -1),
          scale = intent == null ? 0 : intent.getIntExtra("scale", 100);
      battery = n < 0 || scale <= 0 ? -1 : Math.min(100, Math.round(100f * n / scale));
      setContentDescription(
          battery < 0 ? "Open Clock" : "Battery " + battery + " percent. Open Clock");
      invalidate();
    }

    protected void onDraw(Canvas c) {
      super.onDraw(c);
      float r = Math.min(getWidth(), getHeight()) / 2f;
      c.translate(getWidth() / 2f, getHeight() / 2f);
      c.scale(r / 128, r / 128);
      if (landscape) {
        boolean run = !reduced && android.animation.ValueAnimator.areAnimatorsEnabled();
        long elapsed = run ? SystemClock.uptimeMillis() - timeBase : 0;
        float f =
            run && !scene.night && previewIndex <= 0 ? Math.min(1, (now() - dawnStart) / 3400f) : 1;
        scene.draw(c, elapsed, f * f * (3 - 2 * f));
        if (run && live && hasWindowFocus() && isShown() && getWindowVisibility() == VISIBLE)
          postInvalidateDelayed(eco ? 100 : 32);
      }
      pen.setStrokeCap(Paint.Cap.ROUND);
      pen.setStyle(Paint.Style.STROKE);
      pen.setStrokeWidth(3.6f);
      pen.setColor((ink & 0xffffff) | 0x33000000);
      c.drawCircle(0, 0, 124, pen);
      if (battery > 0) {
        pen.setColor(scene.accent);
        c.drawArc(-124, -124, 124, 124, -90, 3.6f * battery, false, pen);
      }
    }
  }

  // Open the normal launcher entry, even when SHOW_ALARMS points at a secondary screen.
  Map<String, Intent> clockApps() {
    PackageManager pm = getPackageManager();
    Intent alarms = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
    Map<String, Intent> clocks = new LinkedHashMap<>();
    for (ResolveInfo match : pm.queryIntentActivities(alarms, 0)) {
      if (!match.activityInfo.exported) continue;
      String pkg = match.activityInfo.packageName;
      Intent main = pm.getLaunchIntentForPackage(pkg);
      if (main != null) clocks.put(pkg, main);
    }
    for (String name :
        new String[] {
          "com.google.android.deskclock",
          "com.android.deskclock",
          "com.sec.android.app.clockpackage",
          "com.coloros.alarmclock",
          "com.oplus.alarmclock",
          "com.vivo.alarmclock",
          "com.huawei.deskclock"
        }) {
      if (clocks.containsKey(name)) continue;
      Intent main = pm.getLaunchIntentForPackage(name);
      if (main != null) clocks.put(name, main);
    }
    return clocks;
  }

  void openClock() {
    Map<String, Intent> clocks = clockApps();
    String selected = get("clockApp");
    if (!selected.isEmpty() && clocks.containsKey(selected)) {
      start(clocks.get(selected));
      return;
    }
    ResolveInfo preferred =
        getPackageManager()
            .resolveActivity(
                new Intent(AlarmClock.ACTION_SHOW_ALARMS), PackageManager.MATCH_DEFAULT_ONLY);
    if (preferred != null && clocks.containsKey(preferred.activityInfo.packageName)) {
      start(clocks.get(preferred.activityInfo.packageName));
      return;
    }
    if (clocks.size() == 1) {
      start(clocks.values().iterator().next());
      return;
    }
    if (!clocks.isEmpty()) {
      chooseClock(true);
      return;
    }
    start(new Intent(AlarmClock.ACTION_SHOW_ALARMS));
  }

  void chooseClock(boolean launch) {
    Options o = new Options();
    if (!launch) o.add("Automatic", () -> put("clockApp", ""));
    PackageManager pm = getPackageManager();
    for (Map.Entry<String, Intent> e : clockApps().entrySet()) {
      String pkg = e.getKey();
      try {
        String name = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        o.add(
            name + " · " + pkg + (pkg.equals(get("clockApp")) ? "  ✓" : ""),
            () -> {
              put("clockApp", pkg);
              if (launch) start(e.getValue());
            });
      } catch (PackageManager.NameNotFoundException ignored) {
      }
    }
    o.showMenu("Clock app");
  }

  void face(LinearLayout page) {
    int side =
        dp(
            Math.min(
                270, Math.max(180, getResources().getConfiguration().screenWidthDp * 67 / 100)));
    FrameLayout frame = new FrameLayout(this);
    page.addView(frame, new LinearLayout.LayoutParams(-1, side));
    dial = new Dial();
    frame.addView(dial, -1, -1);
    dial.battery(registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
    TextClock t = new TextClock(this);
    t.setFormat12Hour(Sky.CLOCK_12);
    t.setFormat24Hour(Sky.CLOCK_24);
    t.setTextColor(ink);
    t.setGravity(17);
    t.setTypeface(Typeface.create("sans-serif-light", 0));
    t.setLetterSpacing(-.045f);
    t.setSingleLine();
    t.setAutoSizeTextTypeUniformWithConfiguration(14, 60, 1, 2);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(side * 75 / 100, side / 3, 17);
    t.setTranslationY(-side * .09f);
    frame.addView(t, lp);
    t.setFocusable(true);
    t.setOnClickListener(v -> openClock());
    t.setOnLongClickListener(
        v -> {
          shortcuts();
          return true;
        });
    frame.post(
        () -> {
          if (dial != null) dial.sync();
          morning(false);
        });
  }

  ScrollView scroll;
  EditText search;
  ListView list;

  void show(boolean all) {
    show(all, "");
  }

  void show(boolean all, String from) {
    if (pull != null) {
      tracking = false;
      retract(false);
    }
    boolean nextSettings = from.equals("Settings") || from.equals("ReturnSettings");
    boolean change =
        drawer != all || inSettings != nextSettings || dashboard != from.equals("Dashboard");
    dashboardDetail = false;
    dashboard = from.equals("Dashboard");
    inSettings = nextSettings;
    drawer = all;
    query = "";
    if (!all || inSettings || dashboard)
      getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
    root.removeAllViews();
    paintTheme();
    body = box(false);
    flex(root, body);
    if (change && !on("still") && android.animation.ValueAnimator.areAnimatorsEnabled()) {
      boolean vertical = from.equals("Up") || from.equals("Down");
      int distance = (int) (root.getWidth() * .38f);
      body.setTranslationX(
          vertical
              ? 0
              : from.equals("Drawer")
                      || from.equals("SwipeLeft")
                      || from.equals("Settings")
                      || dashboard
                  ? distance
                  : from.equals("Back")
                          || from.equals("SwipeRight")
                          || from.equals("ToApps")
                          || from.equals("ReturnSettings")
                      ? -distance
                      : dp(all ? 44 : -44));
      body.setTranslationY(vertical ? root.getHeight() * (from.equals("Up") ? .35f : -.35f) : 0);
      body.setAlpha(.15f);
      body.animate()
          .translationX(0)
          .translationY(0)
          .alpha(1)
          .setDuration(285)
          .setInterpolator(new android.view.animation.PathInterpolator(.2f, .8f, .2f, 1))
          .start();
    }
    if (dashboard) {
      dial = null;
      Dashboard.page(this, body, analyticsTab);
      return;
    }
    if (inSettings) {
      settingsPage(body);
      return;
    }
    if (all) {
      dial = null;
      catalog(body);
      if (on("keyboard")) focus();
      return;
    }
    homePage(body, change);
  }

  void homePage(LinearLayout body, boolean change) {
    scroll = new ScrollView(this);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setFillViewport(true);
    flex(body, scroll);
    LinearLayout page = box(false);
    page.setGravity(Gravity.TOP);
    scroll.addView(page);
    if (!held && !on("later") && !on("seen")) {
      LinearLayout row = box(true);
      page.addView(row);
      button(row, "Make default", 14, accent, this::chooser);
      button(
          row,
          "Later",
          14,
          muted,
          () -> {
            put("later", "1");
            show(false);
          });
      button(row, "Try demo", 14, muted, this::demo);
    }
    page.addView(new View(this), -1, dp(18));
    dial = null;
    if (!on("noClock")) face(page);
    if (!on("noDate")) date(page);

    if (get("day").equals(LocalDate.now().toString()) && !get("today").isEmpty())
      button(page, get("today"), 17, accent, this::today);
    View blank = new View(this);
    page.addView(blank, new LinearLayout.LayoutParams(-1, 0, 1.2f));
    blank.setOnLongClickListener(
        v -> {
          addHome(false);
          return true;
        });
    if (!SessionAlarm.key(this).isEmpty()
        && SessionAlarm.left(this) > 0
        && visible(SessionAlarm.key(this)))
      button(page, "◷  Manage session", 15, accent, () -> sessionPanel(SessionAlarm.key(this)))
          .setGravity(17);
    if (held && compat() && on("active") && !Compatibility.granted(this) && !on("dismissUsage")) {
      LinearLayout setup = box(true);
      page.addView(setup);
      button(setup, "Set up Usage Access", 15, accent, this::compatibilitySettings);
      button(
          setup,
          "Later",
          14,
          muted,
          () -> {
            put("dismissUsage", "1");
            show(false);
          });
    }
    int count = 0;
    for (String k : pins())
      if (visible(k)) {
        TextView favorite = new TextView(this);
        style(favorite, label(k), size + 4, folder(k) ? accent : ink);
        favorite.setTypeface(Typeface.create("sans-serif-light", 0));
        favorite.setGravity(Gravity.CENTER);
        favorite.setMaxWidth(
            dp(Math.max(140, getResources().getConfiguration().screenWidthDp - 68)));
        favorite.setMinWidth(dp(104));
        favorite.setMinHeight(dp(50 + gap));
        favorite.setPadding(dp(14), dp(3), dp(14), dp(3));
        favorite.setBackground(
            new RippleDrawable(
                android.content.res.ColorStateList.valueOf((accent & 0xffffff) | 0x32000000),
                null,
                round(Color.WHITE, 28)));
        favorite.setFocusable(true);
        favorite.setOnClickListener(v -> open(k));
        favorite.setOnLongClickListener(
            v -> {
              actions(k);
              return true;
            });
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-2, -2);
        position.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(favorite, position);
        if (change && motion() && count < 6) {
          View row = page.getChildAt(page.getChildCount() - 1);
          row.setTranslationY(dp(14));
          row.setAlpha(.2f);
          row.animate().alpha(1).translationY(0).setStartDelay(count * 30).setDuration(240).start();
        }
        count++;
      }
    TextView plus =
        button(
            page,
            count == 0 ? "＋  Add to Home" : "＋",
            count == 0 ? 17 : 23,
            count == 0 ? accent : muted,
            () -> addHome(false));
    plus.setContentDescription("Add to Home");
    plus.setGravity(17);
    plus.setMinWidth(dp(48));
    LinearLayout.LayoutParams plusPosition = new LinearLayout.LayoutParams(-2, -2);
    plusPosition.gravity = Gravity.CENTER_HORIZONTAL;
    plus.setLayoutParams(plusPosition);
    View lowerSpace = new View(this);
    page.addView(lowerSpace, new LinearLayout.LayoutParams(-1, 0, .8f));
    lowerSpace.setOnLongClickListener(
        v -> {
          addHome(false);
          return true;
        });
    LinearLayout bar = box(true);
    body.addView(bar);
    corner(bar, true);
    View space = new View(this);
    flex(bar, space);
    space.getLayoutParams().height = dp(54);
    space.setContentDescription("Open all apps");
    space.setFocusable(true);
    space.setOnClickListener(v -> show(true));
    space.setOnLongClickListener(
        v -> {
          settings();
          return true;
        });
    corner(bar, false);
    if (!on("swipeTip")) {
      put("swipeTip", "1");
      root.postDelayed(
          () -> {
            if (live && !drawer) toast("Swipe left for apps · Hold the clock for gestures");
          },
          1200);
    }
  }

  void date(LinearLayout page) {
    TextClock t = new TextClock(this);
    style(t, "", 18, ink);
    String pattern =
        android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd");
    t.setFormat12Hour(pattern);
    t.setFormat24Hour(pattern);
    t.setGravity(17);
    t.setTypeface(Typeface.create("sans-serif-light", 0));
    t.setFocusable(true);
    t.setOnClickListener(
        v ->
            start(
                new Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(
                        "content://com.android.calendar/time/" + System.currentTimeMillis()))));
    page.addView(t);
  }

  ArrayList<String> items(String key) {
    ArrayList<String> a = new ArrayList<>(Arrays.asList(get(key).split("\n")));
    a.removeIf(String::isEmpty);
    return a;
  }

  ArrayList<String> pins() {
    return items("pins");
  }

  void save(String key, List<String> a) {
    put(key, String.join("\n", a));
  }

  boolean folder(String k) {
    return k.startsWith("#");
  }

  boolean visible(String k) {
    return folder(k) ? items("folders").contains(k) : apps.containsKey(k) && !on("hidden" + k);
  }

  String aliasKey(String k) {
    return Sky.webPackage(k) ? "webAlias:" + pkg(k) : "alias" + k;
  }

  String label(String k) {
    if (k.equals("Search")) return k;
    String custom = get(aliasKey(k));
    if (custom.isEmpty() && !p.contains(aliasKey(k))) custom = get("alias" + k);
    return custom.isEmpty() ? apps.getOrDefault(k, "Unavailable") : custom;
  }

  void rename(String k, String name) {
    SharedPreferences.Editor edit =
        p.edit().putString(aliasKey(k), name).putString("alias" + k, name);
    if (site(k)) {
      if (!p.contains("original" + k)) edit.putString("original" + k, get("title" + k));
      String title = name.isEmpty() ? p.getString("original" + k, get("title" + k)) : name;
      edit.putString("title" + k, title).putString("savedName" + k, name);
      apps.put(k, title);
      generation++;
    }
    edit.apply();
  }

  void restoreWebPins(Map<String, String> found) {
    ArrayList<String> list = pins();
    boolean changed = false;
    for (String k : found.keySet()) {
      if (site(k) && get("alias" + k).isEmpty() && !get("savedName" + k).isEmpty())
        put("alias" + k, get("savedName" + k));
      if (!Sky.webPackage(k)) continue;
      String stable = aliasKey(k);
      if (!p.contains(stable)) {
        String name = get("alias" + k);
        if (name.isEmpty())
          for (String old : p.getAll().keySet())
            if (old.startsWith("alias" + pkg(k) + "/") && !get(old).isEmpty()) {
              name = get(old);
              break;
            }
        put(stable, name);
      }
      for (int n = 0; n < list.size(); n++) {
        String old = list.get(n);
        if (!found.containsKey(old) && Sky.sameWebPackage(old, k)) {
          if (on("hidden" + old)) put("hidden" + k, "1");
          list.set(n, k);
          changed = true;
        }
      }
    }
    if (changed) save("pins", new ArrayList<>(new LinkedHashSet<>(list)));
  }

  boolean valid(String key) {
    return visible(get(key)) || get(key).equals("Search");
  }

  void shortcut(String key) {
    if (!valid(key)) return;
    if (get(key).equals("Search")) {
      show(true, key);
      focus();
    } else {
      launchSwipe = key;
      attempt(get(key), 0);
    }
  }

  void focus() {
    search.requestFocus();
    search.postDelayed(
        () -> {
          if (drawer && !inSettings && !dashboard && search.isAttachedToWindow())
            getSystemService(InputMethodManager.class).showSoftInput(search, 1);
        },
        160);
  }

  ArrayList<String> results = new ArrayList<>();

  boolean site(String k) {
    return k.startsWith("site.");
  }

  boolean web(String k) {
    return site(k)
        || websites.containsKey(k)
        || k.contains(".webapk.")
        || k.startsWith("org.chromium.webapk");
  }

  void addPin(String k) {
    ArrayList<String> a = pins();
    if (!a.contains(k)) a.add(k);
    save("pins", a);
    close();
    show(false);
    toast("Added " + label(k) + " to Home");
  }

  void addHome(boolean onlyWeb) {
    ArrayList<String> sorted = new ArrayList<>();
    ArrayList<String> current = pins();
    for (String k : apps.keySet()) if (visible(k) && (!onlyWeb || web(k))) sorted.add(k);
    sorted.sort(Comparator.comparing(this::label, Collator.getInstance()));
    Options o = new Options();
    o.add("＋  Save a website by address", this::saveWebsite);
    if (!onlyWeb) o.add("Shortcuts", () -> addHome(true));
    else {
      o.add(
          "Missing a Chrome shortcut?",
          () ->
              menu(
                  "Set Quiet Home as default, then reopen the site in Chrome and choose Add to Home"
                      + " screen. Shortcuts from another launcher may need adding again. You can"
                      + " also paste its address here.",
                  "Save website",
                  this::saveWebsite));
      o.add(
          "Refresh installed apps",
          () -> {
            webRefresh = true;
            refresh();
          });
    }
    for (String k : sorted)
      o.add(
          (current.contains(k) ? "✓   " : "")
              + label(k)
              + (site(k) ? "  ·  " + Uri.parse(get("url" + k)).getHost() : ""),
          () -> {
            if (current.contains(k)) actions(k);
            else addPin(k);
          });
    o.showMenu(onlyWeb ? "Shortcuts" : "Add to Home");
  }

  boolean webRefresh;

  EditText field(LinearLayout b, String hint) {
    EditText t = new EditText(this);
    t.setHint(hint);
    t.setTextColor(ink);
    t.setHintTextColor(muted);
    t.setSingleLine();
    t.setMinHeight(dp(56));
    b.addView(t);
    return t;
  }

  void saveWebsite() {
    LinearLayout b = panel("Save a website");
    txt(b, "Open a secure link from Home or All apps. Only save addresses you trust.", 15, muted);
    EditText url = field(b, "https://example.com");
    url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
    EditText name = field(b, "Name (optional)");
    name.setFilters(new InputFilter[] {new InputFilter.LengthFilter(60)});
    primary(
        tile(
            b,
            "Add to Home",
            () -> {
              String address = Schedule.secureAddress(url.getText().toString());
              if (address.isEmpty()) {
                url.setError("Enter a valid HTTPS address");
                return;
              }
              String k = "site." + UUID.randomUUID() + "/link";
              ArrayList<String> links = items("links");
              for (String saved : links)
                if (address.equals(get("url" + saved))) {
                  k = saved;
                  break;
                }
              String title = name.getText().toString().trim();
              if (title.isEmpty())
                title = links.contains(k) ? get("title" + k) : Uri.parse(address).getHost();
              if (!links.contains(k)) links.add(k);
              else if (!name.getText().toString().trim().isEmpty()) rename(k, title);
              put("url" + k, address);
              put("title" + k, title);
              put("hidden" + k, "");
              save("links", links);
              apps.put(k, title);
              addPin(k);
            }));
    button(b, "Cancel", 16, muted, this::close).setGravity(17);
    present(b);
  }

  void navButton(LinearLayout nav, String label, int color, Runnable action, boolean left) {
    TextView item = button(nav, label, 15, color, action);
    item.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
    item.setPadding(left ? 0 : dp(12), 0, left ? dp(12) : 0, 0);
    item.setMinWidth(dp(48));
    item.setGravity((left ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL);
  }

  void catalog(LinearLayout body) {
    LinearLayout nav = box(true);
    body.addView(nav);
    nav.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    navButton(nav, "Home", accent, () -> show(false), true);
    // Only fill horizontal space. An unconstrained View takes the whole drawer height.
    nav.addView(new Space(this), new LinearLayout.LayoutParams(0, 0, 1));
    navButton(nav, "Settings", ink, () -> show(true, "Settings"), false);
    body.setFocusableInTouchMode(true);
    body.requestFocus();
    search = new EditText(this);
    search.setSingleLine();
    search.setHint("Search apps");
    search.setTextColor(ink);
    search.setHintTextColor(muted);
    search.setMinHeight(dp(56));
    search.setBackground(round(surface(), 22));
    search.setPadding(dp(18), 0, dp(18), 0);
    if (getResources().getConfiguration().screenHeightDp > 540) txt(body, "All apps", 32, ink);
    body.addView(search);
    list = new ListView(this);
    list.setDivider(null);
    list.setItemsCanFocus(true);
    flex(body, list);
    list.setAdapter(
        new BaseAdapter() {
          public int getCount() {
            return results.size();
          }

          public Object getItem(int n) {
            return results.get(n);
          }

          public long getItemId(int n) {
            return n;
          }

          public View getView(int n, View recycled, ViewGroup parent) {
            LinearLayout group = recycled == null ? box(false) : (LinearLayout) recycled;
            if (recycled == null) {
              txt(group, "", 13, accent);
              group.addView(box(true));
            }
            TextView header = (TextView) group.getChildAt(0);
            String k = results.get(n), initial = initial(k);
            header.setText(initial);
            header.setVisibility(
                query.isEmpty() && (n == 0 || !initial.equals(initial(results.get(n - 1))))
                    ? 0
                    : 8);
            LinearLayout row = (LinearLayout) group.getChildAt(1);
            bind(row, k);
            row.setBackground(folder(k) ? round(surface(), 18) : null);
            return group;
          }
        });
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(Editable e) {}

          public void onTextChanged(CharSequence s, int a, int b, int c) {
            query = s.toString().trim().toLowerCase();
            filter();
          }
        });
    search.setOnEditorActionListener(
        (v, i, e) -> {
          if (!results.isEmpty()) open(results.get(0));
          return true;
        });
    TextView empty = new TextView(this);
    style(empty, "No matches · Find or add a website", 16, accent);
    empty.setOnClickListener(v -> addHome(true));
    body.addView(empty);
    list.setEmptyView(empty);
    filter();
  }

  String initial(String k) {
    if (folder(k)) return "FOLDERS";
    String s = label(k).trim();
    if (s.isEmpty() || !Character.isLetter(s.codePointAt(0))) return "#";
    return s.substring(0, s.offsetByCodePoints(0, 1)).toUpperCase();
  }

  int rank(String s) {
    s = s.toLowerCase();
    return s.equals(query) ? 0 : s.startsWith(query) ? 1 : s.contains(query) ? 2 : 3;
  }

  final Map<String, String> drawerHints = new HashMap<>();

  String sourceHint(String k) {
    if (site(k)) return "Website";
    if (websites.containsKey(k)) return "Shortcut";
    if (Sky.webPackage(k)) return "Web app";
    String id = pkg(k);
    if (id.startsWith("com.google.")) return "Google";
    if (id.startsWith("com.android.")) return "System";
    if (id.startsWith("com.samsung.")) return "Samsung";
    if (id.startsWith("com.microsoft.")) return "Microsoft";
    if (id.startsWith("com.realme.")) return "realme";
    return "App";
  }

  String drawerName(String k) {
    String hint = drawerHints.get(k);
    return hint == null ? label(k) : label(k) + " · " + hint;
  }

  void filter() {
    results.clear();
    drawerHints.clear();
    Map<String, List<String>> groups = new HashMap<>();
    for (String k : apps.keySet())
      if (visible(k))
        groups
            .computeIfAbsent(label(k).trim().toLowerCase(Locale.ROOT), name -> new ArrayList<>())
            .add(k);
    // Resolve duplicates before search so filtering never changes a row's identity.
    for (List<String> group : groups.values()) {
      if (group.size() < 2) continue;
      Collections.sort(group);
      Map<String, Integer> counts = new HashMap<>();
      for (String k : group) counts.merge(sourceHint(k), 1, Integer::sum);
      Map<String, Integer> seen = new HashMap<>();
      for (String k : group) {
        String hint = sourceHint(k);
        if (counts.get(hint) > 1) hint += " " + seen.merge(hint, 1, Integer::sum);
        drawerHints.put(k, hint);
      }
    }
    Map<String, Integer> ranks = new HashMap<>();
    for (String k : apps.keySet())
      if (visible(k)) {
        int r = Math.min(rank(label(k)), rank(apps.get(k)));
        if (drawerHints.containsKey(k)) r = Math.min(r, rank(drawerName(k)));
        if (site(k)) {
          r = Math.min(r, rank(Uri.parse(get("url" + k)).getHost()));
          if (!get("original" + k).isEmpty()) r = Math.min(r, rank(get("original" + k)));
        }
        if (r < 3) {
          results.add(k);
          ranks.put(k, r);
        }
      }
    Collator coll = Collator.getInstance();
    results.sort(
        Comparator.comparingInt((String k) -> ranks.get(k))
            .thenComparing(this::label, coll)
            .thenComparing(this::drawerName, coll));
    for (String k : items("folders")) if (rank(label(k)) < 3) results.add(0, k);
    ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
    list.setSelection(0);
  }

  void bind(LinearLayout row, String k) {
    if (row.getChildCount() == 0) {
      TextView name = button(row, "", size, ink, () -> {});
      // Match the trailing action width while keeping the whole leading area tappable.
      name.setPaddingRelative(dp(54), 0, dp(6), 0);
      name.setSingleLine();
      name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
      TextView more = new TextView(this);
      style(more, "•••", 12, muted);
      more.setGravity(17);
      row.addView(more, dp(48), -2);
    }
    TextView t = (TextView) row.getChildAt(0), m = (TextView) row.getChildAt(1);
    String title = drawerName(k);
    SpannableString display = new SpannableString((folder(k) ? "◇  " : "") + title);
    if (drawerHints.containsKey(k)) {
      int start = label(k).length();
      display.setSpan(
          new android.text.style.RelativeSizeSpan(.74f),
          start,
          display.length(),
          Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      display.setSpan(
          new android.text.style.ForegroundColorSpan(muted),
          start,
          display.length(),
          Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    t.setText(display);
    t.setTextSize(size);
    t.setTypeface(Typeface.create("sans-serif-light", 0));
    t.setTextColor(folder(k) ? accent : ink);
    t.setOnClickListener(v -> open(k));
    t.setOnLongClickListener(
        v -> {
          actions(k);
          return true;
        });
    m.setContentDescription("Actions for " + title);
    m.setFocusable(true);
    m.setOnClickListener(v -> actions(k));
  }

  void move(String k, int pos) {
    ArrayList<String> a = pins();
    if (a.remove(k)) {
      a.add(Math.max(0, Math.min(pos, a.size())), k);
      save("pins", a);
      show(drawer);
    }
  }

  void close() {
    if (dialog != null) dialog.dismiss();
  }

  AlertDialog.Builder builder(String title) {
    close();
    return new AlertDialog.Builder(this, bg == 0xfff8f5ec ? 5 : 4).setTitle(title);
  }

  int surface() {
    return bg == 0xfff8f5ec ? 0xffeae6dc : 0xff202224;
  }

  GradientDrawable round(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setCornerRadius(dp(radius));
    d.setColor(color);
    return d;
  }

  TextView txt(LinearLayout b, String title, int z, int c) {
    TextView t = new TextView(this);
    t.setText(title);
    t.setTextSize(z);
    t.setTextColor(c);
    t.setPadding(dp(5), dp(10), dp(5), dp(10));
    t.setTypeface(Typeface.create(z >= 23 ? "sans-serif-light" : "sans-serif", 0));
    b.addView(t);
    return t;
  }

  TextView tile(LinearLayout b, String s, Runnable action) {
    TextView t = button(b, s, 17, ink, action);
    t.setPadding(dp(16), dp(14), dp(16), dp(14));
    t.setGravity(16 | 3);
    t.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf((accent & 0xffffff) | 0x44000000),
            round(surface(), 17),
            null));
    ((LinearLayout.LayoutParams) t.getLayoutParams()).topMargin = dp(6);
    return t;
  }

  void primary(TextView t) {
    t.setTextColor(bg);
    t.setGravity(17);
    t.setBackground(round(accent, 30));
  }

  LinearLayout panel(String title) {
    close();
    LinearLayout b = box(false);
    b.setGravity(Gravity.TOP);
    b.setPadding(dp(18), dp(12), dp(18), dp(20));
    txt(b, title, title.length() > 42 ? 18 : 29, ink);
    return b;
  }

  void present(LinearLayout b) {
    ScrollView sc = new ScrollView(this);
    sc.addView(b);
    dialog = new AlertDialog.Builder(this, bg == 0xfff8f5ec ? 5 : 4).setView(sc).create();
    Window w = dialog.getWindow();
    w.setBackgroundDrawable(round(bg, 24));
    w.setGravity(Gravity.BOTTOM);
    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    dialog.show();
    w.setLayout(-1, -2);
    if (motion()) {
      sc.setAlpha(.4f);
      sc.setTranslationY(dp(22));
      sc.animate().translationY(0).alpha(1).setDuration(230).start();
    }
  }

  void choose(String title, List<String> values, Consumer<Integer> act) {
    LinearLayout b = panel(title);
    if (values.isEmpty()) txt(b, "Nothing here yet", 16, muted);
    if (values.size() > 24) {
      EditText q = new EditText(this);
      q.setTextColor(ink);
      q.setHintTextColor(muted);
      q.setHint("Find an app");
      q.setSingleLine();
      b.addView(q);
      q.addTextChangedListener(
          new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int n, int c) {}

            public void afterTextChanged(Editable s) {}

            public void onTextChanged(CharSequence s, int a, int n, int c) {
              for (int i = 0; i < values.size(); i++)
                b.getChildAt(i + 2)
                    .setVisibility(
                        values.get(i).toLowerCase().contains(s.toString().trim().toLowerCase())
                            ? 0
                            : 8);
            }
          });
    }
    for (int i = 0; i < values.size(); i++) {
      int index = i;
      String v = values.get(i);
      Runnable select =
          () -> {
            close();
            act.accept(index);
          };
      TextView t = values.size() > 24 ? button(b, v, 17, ink, select) : tile(b, v, select);
      if (index == 0 && v.equals("Pin to Home")) primary(t);
    }
    button(b, "Close", 16, muted, this::close).setGravity(17);
    present(b);
  }

  String[] gestures = {"SwipeLeft", "SwipeRight", "Up", "Down"};

  String gestureLabel(String k) {
    if (k.equals("SwipeLeft")) return "←    Swipe left";
    return k.equals("SwipeRight")
        ? "→    Swipe right"
        : k.equals("Up") ? "↑    Swipe up" : "↓    Swipe down";
  }

  void assign(String app) {
    Options o = new Options();
    for (String k : gestures)
      o.add(
          gestureLabel(k),
          () -> {
            put(k, app);
            show(false);
            toast(gestureLabel(k) + " for " + label(app));
          });
    o.showMenu(label(app));
  }

  void pickGesture(String k) {
    Options o = new Options();
    o.add(
        k.equals("SwipeLeft") ? "All apps" : "No action",
        () -> {
          put(k, "None");
          shortcuts();
        });
    o.add(
        "Search apps",
        () -> {
          put(k, "Search");
          shortcuts();
        });
    ArrayList<String> a = new ArrayList<>(apps.keySet());
    a.sort(Comparator.comparing(this::label, Collator.getInstance()));
    for (String app : a)
      if (visible(app))
        o.add(
            label(app),
            () -> {
              put(k, app);
              show(false);
              toast(gestureLabel(k) + " for " + label(app));
            });
    o.showMenu(gestureLabel(k));
  }

  void shortcuts() {
    LinearLayout b = panel("Gestures");
    txt(b, "Start inside Home, away from the system edges.", 16, muted);
    for (String k : gestures) {
      String value =
          valid(k)
              ? label(get(k))
              : k.equals("SwipeLeft")
                  ? "All apps"
                  : get(k).equals("None") ? "Off" : "Choose an app";
      TextView t = tile(b, gestureLabel(k) + "\n       " + value, () -> pickGesture(k));
      t.setLineSpacing(dp(5), 1);
      t.setTextColor(accent);
      if (valid(k))
        t.setOnLongClickListener(
            v -> {
              close();
              shortcut(k);
              return true;
            });
    }
    txt(
        b,
        "Tap between Camera and Phone for All apps. If favorites scroll, swipe up between Camera"
            + " and Phone.",
        15,
        muted);
    primary(
        tile(
            b,
            "Try on Home",
            () -> {
              close();
              show(false);
            }));
    present(b);
  }

  final String[] hues = {"Apricot", "Mint", "Sky", "Lilac", "Rose", "Gold", "Monochrome"};

  int colorAt(int n) {
    return (bg == 0xfff8f5ec
            ? new int[] {
              0xff994021, 0xff006450, 0xff145785, 0xff654399, 0xff942454, 0xff785400, 0xff252526
            }
            : new int[] {
              0xffffa66e, 0xff87e8c0, 0xff87ccff, 0xffc5adff, 0xffff9dbd, 0xffffd36c, 0xffefefed
            })
        [n];
  }

  int hue() {
    return Math.max(0, Arrays.asList(hues).indexOf(get("hue")));
  }

  void palette() {
    LinearLayout b = panel("Accent color");
    Weather.Light now = weather.new Light();
    tile(
            b,
            "●     Follow weather  ·  " + state("weatherHue"),
            () -> {
              flip("weatherHue");
              close();
              show(false);
            })
        .setTextColor(now.color());
    txt(
        b,
        Sky.NAMES[now.sky]
            + (now.night ? " at night" : " by day")
            + "  ·  "
            + (get("coords").isEmpty() ? "Offline sky" : get("place"))
            + "\nUses the dial sky and time of day. Turn off to restore "
            + hues[hue()]
            + ".",
        14,
        muted);
    button(b, "Dial weather & previews", 16, accent, weather::settings);
    for (int i = 0; i < hues.length; i++) {
      int n = i;
      TextView t =
          tile(
              b,
              "●     " + hues[i] + (!on("weatherHue") && i == hue() ? "     ✓" : ""),
              () -> {
                put("weatherHue", "");
                put("hue", hues[n]);
                close();
                show(false);
              });
      t.setTextColor(colorAt(n));
    }
    present(b);
  }

  void corner(LinearLayout bar, boolean camera) {
    ImageButton icon = new ImageButton(this);
    icon.setImageResource(
        camera ? android.R.drawable.ic_menu_camera : android.R.drawable.ic_menu_call);
    if (!camera) icon.setRotation(-90f);
    icon.setColorFilter(ink);
    icon.setContentDescription(camera ? "Camera" : "Phone");
    icon.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf(accent), round(surface(), 40), null));
    icon.setOnClickListener(
        v -> {
          Intent i =
              new Intent(
                  camera
                      ? android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
                      : Intent.ACTION_DIAL);
          ComponentName cn = i.resolveActivity(getPackageManager());
          if (camera && cn != null) {
            for (String k : apps.keySet())
              if (pkg(k).equals(cn.getPackageName())) {
                open(k);
                return;
              }
          }
          start(i);
        });
    bar.addView(icon, dp(54), dp(54));
  }

  void menu(String title, Object... args) {
    List<String> a = new ArrayList<>();
    for (int i = 0; i < args.length; i += 2) a.add((String) args[i]);
    choose(title, a, i -> ((Runnable) args[i * 2 + 1]).run());
  }

  void menu(String s, String a, Runnable r) {
    menu(s, new Object[] {a, r});
  }

  void ask(String title, String value, int limit, Consumer<String> ok) {
    EditText input =
        new EditText(
            new ContextThemeWrapper(
                this,
                bg == 0xfff8f5ec
                    ? android.R.style.Theme_Material_Light
                    : android.R.style.Theme_Material));
    input.setSingleLine();
    input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(limit)});
    input.setText(value);
    input.selectAll();
    dialog =
        builder(title)
            .setView(input)
            .setPositiveButton("Save", (d, i) -> ok.accept(input.getText().toString().trim()))
            .setNegativeButton("Cancel", null)
            .show();
  }

  void minutes(String title, int def, int max, IntConsumer ok) {
    LinearLayout b = panel(title);
    NumberPicker picker =
        new NumberPicker(
            new ContextThemeWrapper(
                this,
                bg == 0xfff8f5ec
                    ? android.R.style.Theme_Material_Light
                    : android.R.style.Theme_Material));
    picker.setMinValue(1);
    picker.setMaxValue(max);
    picker.setValue(def);
    picker.setWrapSelectorWheel(false);
    b.addView(picker);
    LinearLayout presets = box(true);
    b.addView(presets);
    for (int n : max == 120 ? new int[] {5, 15, 30, 60} : new int[] {15, 30, 60, 120})
      button(presets, "" + n, 16, accent, () -> picker.setValue(n));
    primary(
        tile(
            b,
            "Apply",
            () -> {
              picker.clearFocus();
              int n = picker.getValue();
              close();
              ok.accept(n);
            }));
    button(b, "Cancel", 16, muted, this::close).setGravity(17);
    present(b);
  }

  class Options {
    ArrayList<String> names = new ArrayList<>();
    ArrayList<Runnable> ops = new ArrayList<>();

    void add(String name, Runnable op) {
      names.add(name);
      ops.add(op);
    }

    void showMenu(String title) {
      choose(title, names, i -> ops.get(i).run());
    }
  }

  void actions(String k) {
    Options o = new Options();
    ArrayList<String> a = pins();
    int i = a.indexOf(k);
    o.add(
        i < 0 ? "Pin to Home" : "Unpin",
        () -> {
          if (i < 0) {
            addPin(k);
            return;
          } else a.remove(k);
          save("pins", a);
          show(drawer);
        });
    if (!folder(k)) o.add("Assign a swipe", () -> assign(k));
    if (i > 0) o.add("Move up", () -> move(k, i - 1));
    if (i >= 0 && i < a.size() - 1) o.add("Move down", () -> move(k, i + 1));
    o.add(
        "Rename",
        () ->
            ask(
                "Name",
                label(k),
                50,
                s -> {
                  if (!s.isEmpty()) rename(k, s);
                  show(drawer);
                }));
    if (folder(k)) {
      o.add(
          "Dissolve folder",
          () -> {
            ArrayList<String> f = items("folders");
            f.remove(k);
            save("folders", f);
            a.remove(k);
            save("pins", a);
            for (String app : apps.keySet()) if (get("in" + app).equals(k)) put("in" + app, "");
            show(drawer);
          });
    } else {
      o.add(
          "Reset name",
          () -> {
            rename(k, "");
            show(drawer);
          });
      o.add("Move to folder", () -> folders(k));
      o.add("Launch rules", () -> rules(k));
      o.add(
          "Hide from Quiet Home",
          () ->
              menu(
                  "Android settings can still show this app.",
                  "Hide",
                  () -> {
                    put("hidden" + k, "1");
                    registerApps();
                    a.remove(k);
                    save("pins", a);
                    show(drawer);
                  }));
      if (site(k)) {
        o.add(
            "Remove website",
            () ->
                menu(
                    "Remove " + label(k) + " from Home and All apps?",
                    "Remove",
                    () -> {
                      ArrayList<String> links = items("links");
                      links.remove(k);
                      save("links", links);
                      a.remove(k);
                      save("pins", a);
                      if (k.equals(SessionAlarm.key(this))) SessionAlarm.clear(this);
                      for (Map.Entry<String, ?> entry : p.getAll().entrySet()) {
                        String key = entry.getKey();
                        if (key.endsWith(k) || key.endsWith(pkg(k)) || k.equals(entry.getValue()))
                          p.edit().remove(key).apply();
                      }
                      apps.remove(k);
                      show(drawer);
                    }));
        o.showMenu(label(k) + "\n" + Uri.parse(get("url" + k)).getHost());
        return;
      }
      Uri uri = Uri.fromParts("package", pkg(k), null);
      o.add("App info", () -> start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)));
      if (!websites.containsKey(k))
        o.add("Uninstall via Android", () -> start(new Intent(Intent.ACTION_DELETE, uri)));
    }
    o.showMenu(label(k));
  }

  void folders(String k) {
    Options o = new Options();
    ArrayList<String> f = items("folders");
    o.add(
        "New folder",
        () ->
            ask(
                "Folder name",
                "",
                40,
                s -> {
                  if (s.isEmpty()) return;
                  String id = "#" + UUID.randomUUID();
                  f.add(id);
                  save("folders", f);
                  put("alias" + id, s);
                  put("in" + k, id);
                  show(drawer);
                }));
    for (String id : f)
      o.add(
          label(id),
          () -> {
            put("in" + k, id);
            show(drawer);
          });
    o.add(
        "Remove from folder",
        () -> {
          put("in" + k, "");
          show(drawer);
        });
    o.showMenu("Organize");
  }

  String pkg(String k) {
    return k.split("/")[0];
  }

  long now() {
    return SystemClock.elapsedRealtime();
  }

  long left(String key) {
    if (number(key) == Long.MAX_VALUE) return Long.MAX_VALUE;
    return get("boot" + key)
            .equals("" + Settings.Global.getInt(getContentResolver(), "boot_count", -1))
        ? number("elapsed" + key) - now()
        : number(key) - System.currentTimeMillis();
  }

  void until(String key, int minutes) {
    long duration = minutes * 60000L;
    put("boot" + key, "" + Settings.Global.getInt(getContentResolver(), "boot_count", -1));
    put("elapsed" + key, "" + (now() + duration));
    put(key, "" + (System.currentTimeMillis() + duration));
  }

  String remaining(String key) {
    long t = left(key);
    return t == Long.MAX_VALUE
        ? "until resumed"
        : t <= 0 ? "Off" : ((t + 59999) / 60000) + " min left";
  }

  boolean allowed(String k) {
    return held
        && on("active")
        && left("pause") <= 0
        && !safe.contains(pkg(k))
        && !on("essential" + pkg(k));
  }

  void rules(String k) {
    Options o = new Options();
    String id = pkg(k);
    if (safe.contains(id)) {
      menu("Protected system destination", "Close", () -> {});
      return;
    }
    o.add(
        "Essential  ·  " + state("essential" + id),
        () -> {
          flip("essential" + id);
          rules(k);
        });
    o.add(
        "Opening pause  ·  " + number("delay" + id) + " s",
        () ->
            minutes(
                "Seconds",
                15,
                120,
                n -> {
                  put("delay" + id, "" + n);
                  rules(k);
                }));
    o.add(
        "Choose session length  ·  " + (promptForTime(id) ? "On" : "Off"),
        () -> {
          boolean active = promptForTime(id);
          put("timed" + id, active ? "0" : "1");
          Focus.data(this).edit().remove("left" + id).remove("cool" + id).apply();
          if (active && pkg(SessionAlarm.key(this)).equals(id)) SessionAlarm.clear(this);
          rules(k);
        });
    if (number("delay" + id) > 0)
      o.add(
          "Remove opening pause",
          () -> {
            put("delay" + id, "");
            rules(k);
          });
    o.add(
        "Ask intention  ·  " + state("intent" + id),
        () -> {
          flip("intent" + id);
          rules(k);
        });
    o.add(
        "Block now  ·  " + remaining("block" + id),
        () ->
            minutes(
                "Minutes",
                30,
                1440,
                n -> {
                  until("block" + id, n);
                  rules(k);
                }));
    if (left("block" + id) > 0)
      o.add(
          "Stop block",
          () -> menu("End this block early?", "End block", () -> until("block" + id, 0)));
    if (!site(k) && !websites.containsKey(k)) {
      if (foregroundApp(k)) {
        if (compat() && !Reminder.excluded(id) && !on("essential" + id)) {
          String pref = "overlay:" + id;
          o.add(
              "Overlay reminders  ·  "
                  + (on("overlay") && Settings.canDrawOverlays(this) ? state(pref) : "Set up"),
              () -> {
                if (!on("overlay") || !Settings.canDrawOverlays(this)) {
                  overlaySettings();
                  return;
                }
                flip(pref);
                rules(k);
              });
        }
        limitOption(o, k, "budget", "Daily budget");
        if (promptForTime(id)) limitOption(o, k, "cooldown", "Cooldown");
      } else o.add("Compatibility mode & daily limits", this::compatibilitySettings);
    }
    if (promptForTime(id)) o.add("Timer settings", this::timerSettings);
    o.add("Weekly schedule", () -> schedule(id));
    o.add("Test a 3-second pause", this::demo);
    o.showMenu(
        label(k)
            + (websites.containsKey(k) ? " · Shared browser rules" : "")
            + (allowed(k)
                ? (foregroundApp(k)
                    ? (compat() ? " · Compatibility" : " · Strict")
                    : " · Launcher only")
                : " · Inactive"));
  }

  String pretty(LocalTime time) {
    return time.format(
        java.time.format.DateTimeFormatter.ofPattern(
            android.text.format.DateFormat.is24HourFormat(this) ? "HH:mm" : "h:mm a"));
  }

  String summary(String s) {
    String[] a = s.split(" ");
    String days = "";
    for (int d = 1; d <= 7; d++)
      if (a[0].contains("" + d))
        days +=
            DayOfWeek.of(d).getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())
                + " ";
    LocalTime from = LocalTime.parse(a[1]), to = LocalTime.parse(a[2]);
    return days.trim()
        + "\n"
        + pretty(from)
        + " – "
        + pretty(to)
        + (to.isBefore(from) ? "  ·  Next day" : "");
  }

  void schedule(String id) {
    LinearLayout b = panel("Weekly schedule");
    ArrayList<String> a = items("weekly" + id);
    txt(
        b,
        a.isEmpty() ? "Choose when to block this app." : "Tap a schedule to edit it.",
        16,
        muted);
    for (String s : a) tile(b, summary(s), () -> editSchedule(id, s));
    primary(tile(b, "＋  Add schedule", () -> editSchedule(id, null)));
    if (!a.isEmpty())
      tile(
          b,
          on("skip" + id) ? "Resume schedules" : "Pause schedules",
          () -> {
            flip("skip" + id);
            schedule(id);
          });
    button(b, "Done", 16, ink, this::close).setGravity(17);
    present(b);
  }

  void editSchedule(String id, String old) {
    String[] a = (old == null ? "12345 22:00 07:00" : old).split(" ");
    LocalTime[] time = {LocalTime.parse(a[1]), LocalTime.parse(a[2])};
    LinearLayout b = panel("Weekly schedule");
    txt(b, "Repeat on", 15, muted);
    LinearLayout days = box(true);
    b.addView(days);
    boolean[] selected = new boolean[7];
    for (int i = 0; i < 7; i++) {
      int n = i;
      DayOfWeek day = DayOfWeek.of(i + 1);
      selected[i] = a[0].contains("" + (i + 1));
      TextView t =
          button(
              days,
              day.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
              15,
              ink,
              () -> {});
      t.setPadding(0, 0, 0, 0);
      t.setContentDescription(
          day.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()));
      LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) t.getLayoutParams();
      p.setMargins(dp(2), dp(8), dp(2), dp(16));
      Runnable paint =
          () -> {
            t.setSelected(selected[n]);
            t.setTextColor(selected[n] ? bg : ink);
            t.setBackground(round(selected[n] ? accent : surface(), 30));
          };
      t.setOnClickListener(
          v -> {
            selected[n] = !selected[n];
            paint.run();
          });
      paint.run();
    }
    TextView[] cards = {tile(b, "", () -> {}), tile(b, "", () -> {})};
    TextView duration = txt(b, "", 16, muted);
    Runnable render =
        () -> {
          boolean next = time[1].isBefore(time[0]);
          for (int j = 0; j < 2; j++) {
            String title = j == 0 ? "Starts" : "Ends";
            String part = pretty(time[j]);
            SpannableString t =
                new SpannableString(
                    title + "\n" + part + (j == 1 && next ? "   ·   Next day" : ""));
            t.setSpan(
                new android.text.style.RelativeSizeSpan(1.7f),
                title.length() + 1,
                title.length() + 1 + part.length(),
                33);
            cards[j].setText(t);
            cards[j].setLineSpacing(dp(4), 1);
          }
          long min = (Duration.between(time[0], time[1]).toMinutes() + 1440) % 1440;
          duration.setText(
              min == 0
                  ? "Choose different start and end times"
                  : (min >= 60 ? min / 60 + " h " : "")
                      + (min % 60 > 0 ? min % 60 + " min" : "")
                      + (next ? " · Overnight" : ""));
        };
    render.run();
    for (int j = 0; j < 2; j++) {
      int n = j;
      cards[j].setOnClickListener(
          v -> {
            TimePickerDialog picker =
                new TimePickerDialog(
                    this,
                    bg == 0xfff8f5ec
                        ? android.R.style.Theme_Material_Light_Dialog_Alert
                        : android.R.style.Theme_Material_Dialog_Alert,
                    (widget, h, m) -> {
                      time[n] = LocalTime.of(h, m);
                      render.run();
                    },
                    time[n].getHour(),
                    time[n].getMinute(),
                    android.text.format.DateFormat.is24HourFormat(this));
            picker.show();
            dialog.setOnDismissListener(d -> picker.dismiss());
          });
    }
    primary(
        tile(
            b,
            "Save",
            () -> {
              String daysText = "";
              for (int j = 0; j < 7; j++) if (selected[j]) daysText += j + 1;
              if (daysText.isEmpty() || time[0].equals(time[1])) {
                toast(daysText.isEmpty() ? "Select at least one day" : "Choose different times");
                return;
              }
              ArrayList<String> entries = items("weekly" + id);
              entries.remove(old);
              String rule = daysText + " " + time[0] + " " + time[1];
              if (!entries.contains(rule)) entries.add(rule);
              save("weekly" + id, entries);
              schedule(id);
            }));
    if (old != null)
      button(
              b,
              "Delete schedule",
              16,
              accent,
              () ->
                  menu(
                      "Delete this schedule?",
                      "Delete",
                      () -> {
                        ArrayList<String> entries = items("weekly" + id);
                        entries.remove(old);
                        save("weekly" + id, entries);
                        schedule(id);
                      }))
          .setGravity(17);
    button(b, "Cancel", 16, muted, () -> schedule(id)).setGravity(17);
    present(b);
  }

  String launchSwipe = "";

  FrameLayout stage;
  FrameLayout reveal;
  boolean dispatched;
  final Runnable dismissReveal = this::clearReveal;

  void clearReveal() {
    if (reveal == null) return;
    FrameLayout panel = reveal;
    reveal = null;
    dispatched = false;
    root.removeCallbacks(dismissReveal);
    panel.animate().cancel();
    stage.removeView(panel);
  }

  @Override
  protected void onStop() {
    clearReveal();
    super.onStop();
  }

  FrameLayout appPanel(String k) {
    FrameLayout frame = new FrameLayout(this);
    TextView panel = new TextView(this);
    panel.setText(label(k));
    panel.setTextColor(ink);
    panel.setTextSize(size + 5);
    panel.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
    panel.setGravity(Gravity.CENTER);
    panel.setMaxLines(2);
    panel.setEllipsize(TextUtils.TruncateAt.END);
    panel.setPadding(dp(28), 0, dp(28), 0);
    GradientDrawable glow = new GradientDrawable();
    glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
    glow.setGradientRadius(stage.getWidth() * .82f);
    glow.setColors(new int[] {Scene.mix(bg, accent, .22f), bg});
    frame.setBackground(glow);
    frame.addView(panel, -1, -1);
    return frame;
  }

  void revealApp(String k, long durationMs, Schedule.Edge edge) {
    FrameLayout panel;
    if (pull != null && k.equals(target) && origin == edge) {
      panel = pull;
      pull = null;
      settle();
    } else {
      panel = appPanel(k);
      panel.setTranslationX(edge.x * stage.getWidth());
      panel.setTranslationY(edge.y * stage.getHeight());
      stage.addView(panel, -1, -1);
    }
    reveal = panel;
    long duration = finishTime(panel);
    android.view.animation.PathInterpolator easing =
        new android.view.animation.PathInterpolator(.2f, .65f, .25f, 1);
    panel
        .getChildAt(0)
        .animate()
        .translationX(0)
        .translationY(0)
        .alpha(1)
        .setDuration(duration)
        .setInterpolator(easing)
        .start();
    panel
        .animate()
        .translationX(0)
        .translationY(0)
        .setDuration(duration)
        .setInterpolator(easing)
        .withEndAction(
            () -> {
              if (panel != reveal) return;
              if (!live
                  || !visible(k)
                  || !apps.containsKey(k)
                  || (dialog != null && dialog.isShowing())) {
                clearReveal();
                return;
              }
              // Keep the panel behind the opening window until Android hides Home.
              dispatched = true;
              root.postDelayed(dismissReveal, 1200);
              launchApp(
                  k,
                  durationMs,
                  ActivityOptions.makeCustomAnimation(this, R.anim.app_fade, R.anim.home_exit)
                      .toBundle());
            })
        .start();
  }

  void open(String k) {
    launchSwipe = "";
    if (folder(k)) {
      Options o = new Options();
      for (String a : apps.keySet())
        if (visible(a) && get("in" + a).equals(k)) o.add(label(a), () -> open(a));
      o.add("Folder options", () -> actions(k));
      o.showMenu(label(k));
      return;
    }
    attempt(k, 0);
  }

  boolean reviewSession;
  String pendingSession;
  final Runnable endCheck = () -> checkTimer();

  void checkTimer() {
    root.removeCallbacks(endCheck);
    if (!live) return;
    String k = SessionAlarm.key(this);
    if (k.isEmpty() || !held || !on("active") || left("pause") > 0) {
      if (!get("timerKey").isEmpty()) SessionAlarm.clear(this);
      reviewSession = false;
      return;
    }
    if (!apps.containsKey(k)) return;
    if (!allowed(k) || !visible(k)) {
      SessionAlarm.clear(this);
      return;
    }
    long ms = SessionAlarm.left(this);
    if (ms > 0) root.postDelayed(endCheck, ms + 20);
    if ((reviewSession || ms <= 0) && (dialog == null || !dialog.isShowing())) {
      reviewSession = false;
      sessionPanel(k);
    }
  }

  void sessionPanel(String k) {
    if (k.isEmpty() || !k.equals(SessionAlarm.key(this)) || !visible(k)) {
      show(false);
      return;
    }
    long ms = SessionAlarm.left(this);
    LinearLayout b = panel(ms <= 0 ? "Time is up" : ((ms + 59999) / 60000) + " min left");
    txt(b, label(k), 21, ink);
    txt(
        b,
        websites.containsKey(k)
            ? "Blocking affects this browser and its shortcuts in Quiet Home."
            : "Blocking applies to launches from Quiet Home.",
        15,
        muted);
    primary(
        tile(
            b,
            "Leave app",
            () -> {
              SessionAlarm.clear(this);
              close();
              show(false);
            }));
    tile(
        b,
        "Block for…",
        () ->
            minutes(
                "Block for how many minutes?",
                30,
                1440,
                n -> {
                  if (allowed(k)) {
                    until("block" + pkg(k), n);
                    toast("Blocked for " + n + " min");
                  }
                  SessionAlarm.clear(this);
                  show(false);
                }));
    LinearLayout extensions = box(true);
    TextView more = button(b, "More options  ▾", 14, muted, () -> {});
    more.setGravity(17);
    more.setContentDescription("More options, add time");
    b.addView(extensions);
    extensions.setVisibility(View.GONE);
    for (int n : new int[] {1, 5, 10})
      button(
          extensions,
          "+" + n + " min",
          16,
          accent,
          () -> {
            if (!k.equals(SessionAlarm.key(this))) {
              close();
              return;
            }
            close();
            launchTimed(k, Schedule.extended(SessionAlarm.left(this), n));
          });
    TextView bypass =
        button(
            b,
            "Override once · No reminder",
            15,
            muted,
            () -> {
              SessionAlarm.clear(this);
              close();
              attempt(k, 3);
            });
    bypass.setGravity(Gravity.CENTER);
    bypass.setVisibility(View.GONE);
    more.setOnClickListener(
        v -> {
          boolean open = extensions.getVisibility() != 0;
          extensions.setVisibility(open ? 0 : 8);
          bypass.setVisibility(open ? 0 : 8);
          more.setText(open ? "Less  ▴" : "More options  ▾");
        });
    present(b);
  }

  boolean promptForTime(String id) {
    return Schedule.askDuration(get("timed" + id), number("delay" + id));
  }

  void duration(String k) {
    LinearLayout b = panel("How long do you need?");
    txt(b, label(k), 20, accent);
    boolean foreground = foregroundApp(k);
    String current = foreground ? "" : SessionAlarm.key(this);
    if (!current.isEmpty() && SessionAlarm.left(this) > 0) {
      if (current.equals(k))
        tile(
            b,
            "Resume · " + ((SessionAlarm.left(this) + 59999) / 60000) + " min left",
            () -> {
              close();
              if (SessionAlarm.left(this) > 0) attempt(k, 3);
              else sessionPanel(k);
            });
      txt(b, "Choosing a new timer replaces your current session.", 14, muted);
    }
    txt(
        b,
        foreground
            ? "Pauses when you leave or lock your phone."
            : "Elapsed time continues if you switch apps. Tap the reminder to leave, block or"
                + " extend.",
        15,
        muted);
    LinearLayout presets = box(true);
    b.addView(presets);
    long suggested = number("preset" + pkg(k));
    if (suggested > 0)
      primary(
          tile(
              b,
              "Start " + suggested + " min",
              () -> {
                close();
                launchTimed(k, suggested * 60000L);
              }));
    for (int n : new int[] {1, 5, 10, 15, 30})
      button(
              presets,
              "" + n,
              18,
              accent,
              () -> {
                close();
                launchTimed(k, n * 60000L);
              })
          .setContentDescription(n + " minutes");
    txt(b, "MINUTES", 12, muted).setGravity(17);
    tile(
        b,
        "Custom duration",
        () -> {
          minutes("Minutes · 1 to 180", 10, 180, n -> launchTimed(k, n * 60000L));
          gate = dialog;
        });
    if (foreground) {
      overrideMenu(b, k);
    } else if (!getSystemService(NotificationManager.class).areNotificationsEnabled()) {
      tile(
          b,
          "Enable reminders",
          () -> {
            close();
            pendingSession = k;
            requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 306);
          });
      txt(b, "Without alerts, return Home to see when time is up.", 14, muted);
    } else if (!getSystemService(AlarmManager.class).canScheduleExactAlarms()) {
      tile(
          b,
          "Allow precise timers",
          () -> {
            pendingSession = k;
            start(
                new Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + getPackageName())));
          });
      txt(b, "Android may delay reminders without precise timers.", 14, muted);
    }
    button(b, "Cancel", 16, muted, this::close).setGravity(17);
    present(b);
    gate = dialog;
  }

  public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(code, permissions, results);
    if (code == 309) {
      root.post(
          () -> {
            if (live) compatibilitySettings();
          });
      return;
    }
    if (live && code == 306 && pendingSession != null) {
      String k = pendingSession;
      pendingSession = null;
      root.post(
          () -> {
            if (live && visible(k)) duration(k);
          });
    }
  }

  LinearLayout overrideMenu(LinearLayout b, String k) {
    TextView toggle = button(b, "More options  ▾", 15, muted, () -> {});
    LinearLayout extra = box(false);
    b.addView(extra);
    tile(extra, "Override once  ·  5 min", () -> override(k));
    extra.setVisibility(View.GONE);
    toggle.setOnClickListener(
        v -> {
          boolean open = extra.getVisibility() != View.VISIBLE;
          extra.setVisibility(open ? View.VISIBLE : View.GONE);
          toggle.setText(open ? "Less  ▴" : "More options  ▾");
        });
    return extra;
  }

  void override(String k) {
    close();
    if (!live || !foregroundApp(k) || !apps.containsKey(k)) return;
    launchSwipe = "";
    if (compat()) Compatibility.allowOnce(pkg(k));
    else Focus.allowOnce(pkg(k));
    launchApp(k, 0, null);
  }

  void launchTimed(String k, long ms) {
    if (!live || !visible(k)) return;
    attempt(k, 3, ms);
  }

  void attempt(String k, int step) {
    attempt(k, step, 0);
  }

  void attempt(String k, int step, long durationMs) {
    if (!live) return;
    if (!apps.containsKey(k)) {
      toast("App unavailable");
      return;
    }
    String id = pkg(k);
    if (step == 0
        && k.equals(SessionAlarm.key(this))
        && SessionAlarm.left(this) <= 0
        && allowed(k)) {
      sessionPanel(k);
      return;
    }
    if (allowed(k)) {
      String reason = left("block" + id) > 0 ? "Manual block · " + remaining("block" + id) : "";
      if (!on("skip" + id))
        for (String s : items("weekly" + id))
          if (Schedule.inside(s, LocalDateTime.now())) reason += "\nWeekly · " + summary(s);
      if (foregroundApp(k)) {
        SharedPreferences d = Focus.data(this);
        if (d.getLong("cool" + id, 0) > System.currentTimeMillis()) reason = "Cooling down";
        if (number("budget" + id) > 0
            && LocalDate.now().toString().equals(d.getString("day" + id, ""))
            && d.getLong("used" + id, 0) >= number("budget" + id) * 60000)
          reason = "Daily limit reached";
      }
      if (!reason.isEmpty()) {
        Options o = new Options();
        o.add("Home", () -> show(false));
        o.add("Settings", this::settings);
        if (foregroundApp(k))
          o.add(
              "More options  ▾",
              () ->
                  menu(
                      "Override this block for five minutes?", "Override once", () -> override(k)));
        o.showMenu(label(k) + "\n" + reason);
        return;
      }
      if (step == 0 && number("delay" + id) > 0) {
        countdown(label(k), (int) number("delay" + id), () -> attempt(k, 1), k);
        return;
      }
      if (step < 2 && on("intent" + id)) {
        choose(
            "What brings you to " + label(k) + "?",
            Arrays.asList("Reply", "Look something up", "Other", "Skip"),
            i -> attempt(k, 2));
        gate = dialog;
        return;
      }
    }
    if (step < 3
        && compat()
        && foregroundApp(k)
        && allowed(k)
        && promptForTime(id)
        && Focus.data(this).getLong("left" + id, -1) == 0) {
      expiredUsage(k);
      return;
    }
    if (allowed(k)
        && step < 3
        && promptForTime(id)
        && (!foregroundApp(k) || Focus.data(this).getLong("left" + id, -1) < 0)) {
      duration(k);
      return;
    }
    Schedule.Edge edge = Schedule.edge(launchSwipe, motion());
    launchSwipe = "";
    if (edge != null && stage.isLaidOut()) revealApp(k, durationMs, edge);
    else launchApp(k, durationMs, null);
  }

  void launchApp(String k, long durationMs, Bundle options) {
    try {
      if (site(k)) {
        String address = Schedule.secureAddress(get("url" + k));
        if (address.isEmpty()) {
          clearReveal();
          toast("Website unavailable");
          return;
        }
        startActivity(
            new Intent(Intent.ACTION_VIEW, Uri.parse(address))
                .addCategory(Intent.CATEGORY_BROWSABLE),
            options);
      } else if (k.contains("/@")) {
        ShortcutInfo si = websites.get(k);
        if (si == null) {
          clearReveal();
          toast("Shortcut unavailable");
          return;
        }
        getSystemService(LauncherApps.class).startShortcut(si, null, options);
      } else
        startActivity(
            Intent.makeMainActivity(ComponentName.unflattenFromString(k))
                .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            options);
    } catch (Exception e) {
      clearReveal();
      toast("Unable to open " + label(k));
      return;
    }
    Habits.launched(this, k);
    if (durationMs > 0 && allowed(k) && foregroundApp(k)) {
      Focus.data(this).edit().putLong("left" + pkg(k), durationMs).apply();
    } else if (durationMs > 0 && allowed(k)) {
      try {
        SessionAlarm.start(this, k, durationMs);
      } catch (RuntimeException e) {
        toast("Reminder unavailable. Return Home to check your timer.");
      }
    }
  }

  void countdown(String name, int seconds, Runnable done, String k) {
    LinearLayout b = panel(name);
    long end = now() + seconds * 1000L;
    class TimerRing extends View {
      Paint pen = new Paint(1);

      TimerRing() {
        super(Home.this);
      }

      protected void onDraw(Canvas c) {
        float r = Math.min(getWidth(), getHeight()) * .44f;
        c.translate(getWidth() / 2f, getHeight() / 2f);
        long left = Math.max(0, end - now());
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(dp(4));
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setColor(surface());
        c.drawCircle(0, 0, r, pen);
        pen.setColor(accent);
        c.drawArc(-r, -r, r, r, -90, 360f * left / (seconds * 1000), false, pen);
        pen.setColor(ink);
        pen.setStyle(Paint.Style.FILL);
        pen.setTextAlign(Paint.Align.CENTER);
        pen.setTypeface(Typeface.create("sans-serif-light", 0));
        pen.setTextSize(r * .72f);
        c.drawText("" + ((left + 999) / 1000), 0, r * .12f, pen);
        pen.setTextSize(r * .18f);
        c.drawText("seconds", 0, r * .48f, pen);
        if (left > 0 && motion()) postInvalidateOnAnimation();
      }
    }
    TimerRing ring = new TimerRing();
    b.addView(ring, -1, dp(224));
    TextView message = txt(b, "Take a breath", 24, ink);
    message.setGravity(17);
    TextView next =
        tile(
            b,
            "Continue",
            () -> {
              if (now() >= end && live) {
                close();
                done.run();
              }
            });
    next.setGravity(17);
    next.setEnabled(false);
    next.setAlpha(.45f);
    if (k != null && foregroundApp(k)) overrideMenu(b, k);
    button(b, "Cancel", 16, muted, this::close).setGravity(17);
    present(b);
    gate = dialog;
    ring.post(
        new Runnable() {
          public void run() {
            if (!ring.isAttachedToWindow()) return;
            long left = end - now();
            ring.invalidate();
            ring.setContentDescription(Math.max(0, (left + 999) / 1000) + " seconds remaining");
            if (left > 0) ring.postDelayed(this, Math.min(1000, left));
            else {
              message.setText("Ready when you are");
              next.setEnabled(true);
              next.setAlpha(1);
              primary(next);
            }
          }
        });
  }

  void demo() {
    countdown(
        "Practice  ·  Mock Messages",
        3,
        () -> menu("Practice  ·  2 simulated alerts. No app was opened.", "Finish", () -> {}),
        null);
  }

  void today() {
    ask(
        "Pin until midnight · blank to clear",
        get("today"),
        100,
        s -> {
          put("today", s);
          put("day", LocalDate.now().toString());
          show(false);
        });
  }

  void updates() {
    Options o = new Options();
    if (!getPackageManager().canRequestPackageInstalls())
      o.add(
          "Allow updates in Android",
          () ->
              start(
                  new Intent(
                      Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                      Uri.parse("package:" + getPackageName()))));
    o.add("Check and install latest", () -> Updates.manual(this));
    if (!getSystemService(NotificationManager.class).areNotificationsEnabled())
      o.add(
          "Enable update notifications",
          () ->
              requestPermissions(
                  new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 307));
    o.add(
        "Automatic updates · " + state("autoUpdate"),
        () -> {
          if (on("autoUpdate")) {
            flip("autoUpdate");
            Updates.schedule(this);
            updates();
          } else
            menu(
                "Check GitHub about every 12 hours on unmetered networks and install signed"
                    + " updates. Android may ask you to confirm. Updating restarts Quiet Home.",
                "Enable",
                () -> {
                  flip("autoUpdate");
                  Updates.schedule(this);
                  updates();
                });
        });
    o.add(
        "Release notes",
        () -> start(new Intent(Intent.ACTION_VIEW, Uri.parse(Updates.BASE + "/releases"))));
    String checked =
        number("checkedAt") == 0
            ? "Not checked yet"
            : "Last checked "
                + java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                    .format(new java.util.Date(number("checkedAt")));
    o.showMenu("Quiet Home " + Updates.version(this) + "\n" + checked + "\n" + get("updateStatus"));
  }

  void timerSettings() {
    Options o = new Options();
    o.add("Compatibility mode", this::compatibilitySettings);
    o.add("Strict mode", this::focusSettings);

    if (!SessionAlarm.key(this).isEmpty())
      o.add("Manage current session", () -> sessionPanel(SessionAlarm.key(this)));
    if (!getSystemService(NotificationManager.class).areNotificationsEnabled())
      o.add(
          "Allow timer notifications",
          () ->
              requestPermissions(
                  new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 306));
    o.add(
        "Notification settings",
        () ->
            start(
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));
    o.add(
        "Precise reminders · "
            + (getSystemService(AlarmManager.class).canScheduleExactAlarms() ? "On" : "Off"),
        () ->
            start(
                new Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + getPackageName()))));
    o.showMenu("Session timers");
  }

  boolean foregroundApp(String k) {
    return (Focus.ready() || usageReady())
        && !site(k)
        && !websites.containsKey(k)
        && p.getStringSet("eligible", Collections.emptySet()).contains(pkg(k));
  }

  void registerApps() {
    if (!on("strict") && !(compat() && Compatibility.granted(this))) return;
    Set<String> ids = new HashSet<>();
    for (String k : apps.keySet())
      if (!site(k) && !websites.containsKey(k) && !safe.contains(pkg(k))) ids.add(pkg(k));
    Set<String> visiblePackages = new HashSet<>();
    for (String k : apps.keySet())
      if (visible(k) && !site(k) && !websites.containsKey(k) && ids.contains(pkg(k)))
        visiblePackages.add(pkg(k));
    p.edit()
        .putStringSet("visiblePackages", visiblePackages)
        .putStringSet("eligible", ids)
        .putInt("focusAccent", accent)
        .apply();
  }

  boolean timerRequest;
  int habitRequest;
  String usageRequest;
  boolean returnFromUsage;
  boolean usageStarting;

  void readUsageRequest(Intent i) {
    if (Practice.OPEN.equals(i.getAction())) timerRequest = true;
    if (Habits.OPEN.equals(i.getAction())) habitRequest = i.getIntExtra("habit", 0);
    if (Compatibility.OPEN.equals(i.getAction())) usageRequest = i.getStringExtra("id");
  }

  void handleUsageRequest() {
    if (usageRequest == null || !live) return;
    String id = usageRequest;
    usageRequest = null;
    if (id.isEmpty()) {
      compatibilitySettings();
      return;
    }
    for (String k : apps.keySet()) {
      if (!pkg(k).equals(id) || !visible(k) || !foregroundApp(k) || !allowed(k)) continue;
      if (Compatibility.running != null
          && Compatibility.running.limit(id) == Schedule.Gate.BUDGET) {
        rules(k);
        return;
      }
      if (promptForTime(id) && Focus.data(this).getLong("left" + id, -1) <= 0) {
        if (Focus.data(this).getLong("left" + id, -1) == 0) expiredUsage(k);
        else duration(k);
      } else rules(k);
      return;
    }
    compatibilitySettings();
  }

  void expiredUsage(String k) {
    LinearLayout b = panel("Time is up");
    String id = pkg(k);
    txt(b, label(k), 21, accent);
    txt(
        b,
        "Compatibility mode reminds you. You can still open apps outside Quiet Home.",
        15,
        muted);
    primary(
        tile(
            b,
            "Leave app",
            () -> {
              Focus.data(this).edit().remove("left" + id).apply();
              close();
              show(false);
            }));
    tile(
        b,
        "Block for…",
        () ->
            minutes(
                "Minutes",
                30,
                1440,
                n -> {
                  until("block" + id, n);
                  Focus.data(this).edit().remove("left" + id).apply();
                  show(false);
                }));
    LinearLayout extra = overrideMenu(b, k);
    LinearLayout extensions = box(true);
    extra.addView(extensions, 0);
    for (int n : new int[] {1, 5, 10})
      button(
          extensions,
          "+" + n + " min",
          16,
          accent,
          () -> {
            close();
            launchTimed(k, n * 60000L);
          });
    present(b);
    gate = dialog;
  }

  boolean compat() {
    return Compatibility.selected(p);
  }

  boolean usageReady() {
    return compat() && Compatibility.running != null && Compatibility.ready(this);
  }

  void syncUsage() {
    if (!live) return;
    if (!held || !compat() || !on("active") || !Compatibility.granted(this)) {
      if (Compatibility.running != null || usageStarting) Compatibility.stop(this);
      usageStarting = false;
      return;
    }
    if (Compatibility.running != null || usageStarting) return;
    usageStarting = true;
    try {
      startForegroundService(new Intent(this, Compatibility.class));
      root.postDelayed(
          () -> {
            usageStarting = false;
            if (live && compat() && Compatibility.running == null)
              toast("Usage timer stopped · Check Compatibility mode");
          },
          1500);
    } catch (RuntimeException unavailable) {
      usageStarting = false;
      toast("Usage timer unavailable · Using elapsed reminders");
    }
  }

  void selectMode(String mode) {
    if (!mode.equals("compat")) Compatibility.stop(this);
    if (!mode.equals("strict")) {
      Focus.home();
      if (Focus.service != null) Focus.service.disableSelf();
    }
    p.edit().putString("mode", mode).putString("strict", mode.equals("strict") ? "1" : "").apply();
    if (mode.equals("elapsed")) p.edit().remove("eligible").apply();
    if (!mode.equals("elapsed")) {
      SessionAlarm.clear(this);
      put("active", "1");
      registerApps();
    }
    syncUsage();
    show(false);
  }

  boolean returnFromOverlay;

  void overlaySettings() {
    LinearLayout b = panel("Overlay reminders");
    boolean allowed = Settings.canDrawOverlays(this);
    boolean enabled = on("overlay");
    txt(
        b,
        "Show a Quiet Home screen when a session ends, a limit is reached or an external launch"
            + " needs a timer. Only apps you select can trigger it.",
        16,
        ink);
    txt(
        b,
        "Keep payment and banking apps unselected. Some apps may reject display permissions."
            + " Android can delay app changes or hide overlays.",
        15,
        muted);
    if (!compat() || !Compatibility.granted(this) || !held || !on("active")) {
      tile(b, "Set up Compatibility mode", this::compatibilitySettings);
    } else {
      if (!enabled || !allowed)
        primary(
            tile(
                b,
                allowed ? "Enable overlay reminders" : "Allow display over other apps",
                () -> {
                  put("overlay", "1");
                  if (allowed) {
                    overlaySettings();
                    return;
                  }
                  returnFromOverlay = true;
                  close();
                  try {
                    startActivity(
                        new Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                  } catch (RuntimeException e) {
                    start(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
                  }
                }));
      if (enabled)
        tile(
            b,
            "Use notifications only",
            () -> {
              put("overlay", "");
              overlaySettings();
            });
      if (allowed)
        tile(
            b,
            "Manage Android display permission",
            () -> {
              close();
              returnFromOverlay = true;
              start(
                  new Intent(
                      Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                      Uri.parse("package:" + getPackageName())));
            });
      if (enabled && allowed) {
        txt(b, "Choose apps", 21, accent);
        txt(
            b,
            "Set a session length, budget or block in Launch rules to add an app here.",
            15,
            muted);
        Set<String> shown = new HashSet<>();
        ArrayList<String> sorted = new ArrayList<>(apps.keySet());
        sorted.sort(Comparator.comparing(this::label, Collator.getInstance()));
        for (String k : sorted) {
          String id = pkg(k);
          if (!visible(k)
              || site(k)
              || websites.containsKey(k)
              || safe.contains(id)
              || Reminder.excluded(id)
              || on("essential" + id)
              || !shown.add(id)) continue;
          String pref = "overlay:" + id;
          if (!on(pref)
              && !promptForTime(id)
              && number("budget" + id) == 0
              && left("block" + id) <= 0
              && get("weekly" + id).isEmpty()) continue;
          TextView t = tile(b, drawerName(k) + "  ·  " + state(pref), () -> {});
          t.setOnClickListener(
              v -> {
                flip(pref);
                t.setText(drawerName(k) + "  ·  " + state(pref));
                t.setTextColor(on(pref) ? accent : ink);
              });
          t.setTextColor(on(pref) ? accent : ink);
        }
      }
    }
    button(b, "Done", 16, accent, this::close).setGravity(Gravity.CENTER);
    present(b);
  }

  void compatibilitySettings() {
    LinearLayout b = panel("Compatibility mode");
    boolean granted = Compatibility.granted(this);
    String status =
        !compat()
            ? "Off"
            : !held
                ? "Choose Quiet Home as default"
                : !on("active")
                    ? "Launch rules off"
                    : !granted
                        ? "Usage Access needed · Elapsed reminders"
                        : left("pause") > 0
                            ? "Rules paused"
                            : usageReady()
                                ? "On · Foreground time"
                                : usageStarting
                                    ? "Starting timers…"
                                    : "Timer stopped · Elapsed reminders";
    txt(b, status, 17, accent);
    txt(
        b,
        "Android Usage Access reports which app is in front. Only configured apps count toward"
            + " local timers and daily totals. A persistent notification keeps timers running.",
        16,
        ink);
    txt(
        b,
        "No Accessibility required. Reminders use notifications unless you enable overlays for"
            + " selected apps.",
        15,
        muted);
    if (!held) tile(b, "Make default", this::chooser);
    else if (!compat() || !on("active"))
      primary(
          tile(
              b,
              "Use Compatibility mode",
              () -> {
                selectMode("compat");
                compatibilitySettings();
              }));
    else {
      TextView access =
          tile(
              b,
              granted ? "Usage Access  ·  Allowed" : "Allow Usage Access",
              () -> {
                close();
                returnFromUsage = true;
                Intent intent =
                    new Intent(
                        Settings.ACTION_USAGE_ACCESS_SETTINGS,
                        Uri.parse("package:" + getPackageName()));
                try {
                  startActivity(intent);
                } catch (RuntimeException e) {
                  start(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                }
              });
      if (!granted) primary(access);
      tile(
          b,
          "Overlay reminders  ·  "
              + (on("overlay") && Settings.canDrawOverlays(this) ? "On" : "Off"),
          this::overlaySettings);
      if (granted && !usageReady() && !usageStarting)
        tile(
            b,
            "Restart timers",
            () -> {
              syncUsage();
              compatibilitySettings();
            });
      if (!getSystemService(NotificationManager.class).areNotificationsEnabled())
        tile(
            b,
            "Allow notifications for time limits",
            () -> {
              close();
              requestPermissions(
                  new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 309);
            });
      tile(b, "Sessions & daily usage", this::balances);
      tile(
          b,
          "Use elapsed reminders",
          () -> {
            selectMode("elapsed");
            compatibilitySettings();
          });
    }
    tile(
        b,
        "Erase session and usage data",
        () ->
            menu(
                "Erase all foreground timers and daily totals?",
                "Erase",
                () -> {
                  Focus.clear(this);
                  compatibilitySettings();
                }));
    present(b);
  }

  void focusSettings() {
    LinearLayout b = panel("Strict mode");
    txt(
        b,
        !on("strict")
            ? (compat() ? "Off · Compatibility selected" : "Off · Elapsed reminders")
            : Focus.ready()
                ? "On · Foreground time"
                : !held
                    ? "Choose Quiet Home as default"
                    : !on("active")
                        ? "Enable launch rules"
                        : left("pause") > 0 ? "Rules paused" : "Waiting for Accessibility",
        17,
        accent);
    txt(
        b,
        "For apps with session limits, count time only while the app is in front. Links and"
            + " notifications skip the opening pause. An active session resumes automatically.",
        16,
        ink);
    txt(
        b,
        "Android Accessibility reports app changes. Quiet Home uses package names to show limits"
            + " over apps and return Home when you choose Leave. Timer totals stay on this phone."
            + " No screen text or links are read.",
        15,
        muted);
    if (!held) tile(b, "Make default", this::chooser);
    else if (!on("strict"))
      primary(
          tile(
              b,
              "Enable strict mode",
              () -> {
                selectMode("strict");
                close();
                if (Focus.service == null)
                  start(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                else focusSettings();
              }));
    else {
      if (Focus.service == null)
        primary(
            tile(
                b,
                "Enable Quiet Home timers in Accessibility",
                () -> start(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
      if (!on("active"))
        tile(
            b,
            "Enable launch rules",
            () -> {
              put("active", "1");
              focusSettings();
            });
      tile(
          b,
          "Wait 15 seconds to extend  ·  " + state("friction"),
          () -> {
            flip("friction");
            focusSettings();
          });
      tile(b, "Sessions & daily usage", this::balances);
      tile(
          b,
          "Use elapsed reminders",
          () -> {
            selectMode("elapsed");
            focusSettings();
          });
    }
    tile(
        b,
        "Erase foreground timers and usage",
        () ->
            menu(
                "Erase all remaining sessions, cooldowns and usage totals?",
                "Erase",
                () -> {
                  Focus.clear(this);
                  focusSettings();
                }));
    present(b);
  }

  void balances() {
    Options o = new Options();
    SharedPreferences d = Focus.data(this);
    Set<String> seen = new HashSet<>();
    for (String k : apps.keySet()) {
      String id = pkg(k);
      if (!visible(k)
          || site(k)
          || websites.containsKey(k)
          || !seen.add(id)
          || !d.contains("used" + id)) continue;
      long used =
          LocalDate.now().toString().equals(d.getString("day" + id, ""))
              ? d.getLong("used" + id, 0)
              : 0;
      long left = d.getLong("left" + id, -1);
      o.add(
          label(k)
              + "  ·  "
              + used / 60000
              + " min today"
              + (left < 0 ? "" : "  ·  " + ((left + 59999) / 60000) + " min left"),
          () ->
              menu(
                  "End this session and keep today's total?",
                  "End session",
                  () -> {
                    d.edit().remove("left" + id).apply();
                    balances();
                  }));
    }
    o.showMenu("Foreground time");
  }

  void limitOption(Options o, String k, String key, String name) {
    String pref = key + pkg(k);
    o.add(
        name + "  ·  " + (number(pref) == 0 ? "Off" : number(pref) + " min"),
        () ->
            minutes(
                name + " in minutes",
                number(pref) == 0 ? 15 : (int) number(pref),
                1440,
                n -> {
                  put(pref, "" + n);
                  rules(k);
                }));
    if (number(pref) > 0)
      o.add(
          "Remove " + name.toLowerCase(),
          () -> {
            put(pref, "");
            rules(k);
          });
  }

  class SettingsMenu extends Options {
    Map<String, Options> groups = new LinkedHashMap<>();
    List<String> keywords = new ArrayList<>();
    String group = "", tags = "";

    void section(String title, String hints) {
      group = title;
      tags = hints;
    }

    @Override
    void add(String name, Runnable action) {
      super.add(name, action);
      keywords.add((name + " " + group + " " + tags).toLowerCase(Locale.ROOT));
      groups.computeIfAbsent(group, key -> new Options()).add(name, action);
    }

    void populate(LinearLayout b) {
      EditText q = new EditText(Home.this);
      q.setSingleLine();
      q.setHint("Search settings");
      q.setHintTextColor(muted);
      q.setTextColor(ink);
      q.setBackground(round(surface(), 20));
      q.setPadding(dp(16), 0, dp(16), 0);
      q.setMinHeight(dp(50));
      b.addView(q);
      LinearLayout results = box(false);
      b.addView(results);
      b.setFocusableInTouchMode(true);
      b.requestFocus();
      Consumer<String> render =
          raw -> {
            results.removeAllViews();
            String query = raw.trim().toLowerCase(Locale.ROOT);
            if (query.isEmpty()) {
              groups.forEach(
                  (title, options) ->
                      tile(
                          results,
                          title + "    ›",
                          () -> {
                            close();
                            if (options.names.size() == 1) options.ops.get(0).run();
                            else options.showMenu(title);
                          }));
            } else {
              for (int i = 0; i < names.size(); i++) {
                int index = i;
                if (keywords.get(i).contains(query))
                  tile(
                      results,
                      names.get(i),
                      () -> {
                        close();
                        ops.get(index).run();
                      });
              }
              if (results.getChildCount() == 0) txt(results, "No matching settings", 16, muted);
            }
          };
      q.addTextChangedListener(
          new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int n, int c) {}

            public void afterTextChanged(Editable s) {
              render.accept(s.toString());
            }

            public void onTextChanged(CharSequence s, int a, int n, int c) {}
          });
      render.accept("");
    }
  }

  void settingsPage(LinearLayout page) {
    LinearLayout nav = box(true);
    page.addView(nav);
    navButton(nav, "All apps", accent, () -> show(true, "ToApps"), true);
    nav.addView(new Space(this), new LinearLayout.LayoutParams(0, 0, 1));
    navButton(nav, "Habits & analytics", ink, () -> openDashboard(false), false);
    ScrollView sc = new ScrollView(this);
    flex(page, sc);
    LinearLayout b = box(false);
    b.setGravity(Gravity.TOP);
    sc.addView(b);
    txt(b, "Settings", 32, ink);
    settingsMenu().populate(b);
  }

  void settings() {
    if (inSettings) {
      close();
      show(true, "Settings");
      return;
    }
    LinearLayout b = panel("Settings");
    settingsMenu().populate(b);
    present(b);
  }

  SettingsMenu settingsMenu() {
    SettingsMenu o = new SettingsMenu();
    o.section("Home & gestures", "launcher");
    o.add(held ? "Default Home  ·  Change" : "Preview  ·  Make default", this::chooser);
    o.add("Add to Home", () -> addHome(false));
    o.section("Display & dial", "");
    o.tags = "weather colour automatic follow";
    o.add("Accent color  ·  " + (on("weatherHue") ? "Weather" : hues[hue()]), this::palette);
    o.add("Dial weather  ·  " + (get("coords").isEmpty() ? "Offline" : "Live"), weather::settings);
    o.add(
        "Preview sunrise",
        () -> {
          show(false);
          if (!motion() || on("plain") || on("noClock"))
            toast("Enable motion, clock and sunrise in Appearance");
          else morning(true);
        });
    o.tags = "theme reduce motion text spacing landscape date";
    o.add("Appearance", () -> appearance(new HashMap<>()));
    o.tags = "";
    o.add("Clock app", () -> chooseClock(false));
    o.section("Home & gestures", "swipe");
    o.add("Gestures", this::shortcuts);
    o.tags = "";
    o.add(
        "Auto-open keyboard  ·  " + state("keyboard"),
        () -> {
          flip("keyboard");
          settings();
        });
    o.add(
        "Hidden apps",
        () -> {
          Options h = new Options();
          for (String k : apps.keySet())
            if (on("hidden" + k))
              h.add(
                  label(k),
                  () -> {
                    Options a = new Options();
                    a.add("Open", () -> open(k));
                    a.add(
                        "Restore",
                        () -> {
                          put("hidden" + k, "");
                          registerApps();
                          show(true);
                        });
                    a.showMenu(label(k));
                  });
          h.showMenu("Hidden here only · visible in Android");
        });
    o.section("Shortcuts", "chrome web apps links website");
    o.add("Shortcuts", () -> addHome(true));
    o.section("Habits & analytics", "reminder repeat routine saved usage limits");
    o.add("Habits", () -> Habits.show(this));
    o.add("Habit banners", () -> HabitBanner.settings(this));
    o.add("Analytics", () -> Analytics.show(this));
    o.section("Timers & focus", "usage access banking foreground permissions");
    o.add(
        "Compatibility mode  ·  " + (!compat() ? "Off" : usageReady() ? "On" : "Setup"),
        this::compatibilitySettings);
    o.tags = "display over other apps popup";
    o.add("Overlay reminders", this::overlaySettings);
    o.tags = "accessibility override extension foreground";
    o.add(
        "Strict mode  ·  " + (Focus.ready() ? "On" : on("strict") ? "Setup" : "Off"),
        this::focusSettings);
    o.tags = "notification alarm session daily usage";
    o.add("Session timers", this::timerSettings);
    if (on("strict") || compat()) o.add("Sessions & daily usage", this::balances);
    o.tags = "";
    o.add("Today priority", this::today);
    o.tags = "budget limit schedule cooldown block delay";
    o.add(
        "Launch rules  ·  "
            + (!held
                ? "Needs default Home"
                : !on("active") ? "Off" : left("pause") > 0 ? "Paused" : "Ready"),
        () -> {
          Options r = new Options();
          if (!held) r.add("Make default", this::chooser);
          else
            r.add(
                on("active") ? "Turn off rules" : "Reactivate",
                () -> {
                  flip("active");
                  syncUsage();
                  if (!on("active")) SessionAlarm.clear(this);
                  settings();
                });
          for (String k : apps.keySet()) if (visible(k)) r.add(label(k), () -> rules(k));
          r.showMenu(
              Focus.ready()
                  ? "Launch rules · Strict mode"
                  : usageReady() ? "Launch rules · Compatibility" : "Launch rules · Home only");
        });
    o.tags = "";
    o.add(
        "Pause all interventions  ·  " + remaining("pause"),
        () ->
            choose(
                "Pause all",
                Arrays.asList("15 minutes", "One hour", "Until resumed", "Resume now"),
                i -> {
                  if (i != 3) SessionAlarm.clear(this);
                  if (i == 2) put("pause", "" + Long.MAX_VALUE);
                  else until("pause", new int[] {15, 60, 0, 0}[i]);
                  settings();
                }));
    o.section("System & help", "");
    o.add(
        "Device-wide color correction",
        () -> start(new Intent("android.settings.COLOR_CORRECTION_SETTINGS")));
    o.add("App updates · " + state("autoUpdate"), this::updates);
    o.add("Help & practice", this::help);
    o.add("Reset options", this::reset);
    return o;
  }

  String[] appearanceKeys = {
    "theme", "large", "airy", "middle", "right", "noClock", "noDate", "plain", "still"
  };

  void appearance(Map<String, String> before) {
    if (before.isEmpty()) for (String k : appearanceKeys) before.put(k, get(k));
    Options o = new Options();
    o.add("Apply", () -> show(false));
    o.add(
        "Theme  ·  " + (get("theme").isEmpty() ? "Dark" : get("theme")),
        () -> {
          List<String> themes = Arrays.asList("Dark", "Paper", "Black", "System");
          put("theme", themes.get((Math.max(0, themes.indexOf(get("theme"))) + 1) % 4));
          appearance(before);
        });
    String[] titles = {
      "",
      "Large text",
      "Extra spacing",
      "Center",
      "Align right",
      "Hide clock",
      "Hide date",
      "Hide landscape",
      "Reduce motion"
    };
    for (int i = 1; i < titles.length; i++) {
      String k = appearanceKeys[i];
      o.add(
          titles[i] + "  ·  " + state(k),
          () -> {
            flip(k);
            if (k.equals("right")) put("middle", "");
            if (k.equals("middle")) put("right", "");
            appearance(before);
          });
    }
    o.add(
        "Restore defaults",
        () -> {
          for (String k : appearanceKeys) put(k, "");
          appearance(before);
        });
    show(false);
    dialog =
        builder("Preview changes")
            .setItems(o.names.toArray(new String[0]), (d, i) -> o.ops.get(i).run())
            .setNegativeButton(
                "Cancel",
                (d, i) -> {
                  before.forEach(this::put);
                  show(false);
                })
            .setCancelable(false)
            .show();
    dialog.getWindow().setGravity(Gravity.BOTTOM);
    dialog.getWindow().setLayout(-1, dp(320));
  }

  void reset() {
    choose(
        "Reset",
        Arrays.asList(
            "Reset appearance", "Clear Today data", "Forget launch rules", "Reset everything"),
        i ->
            menu(
                new String[] {
                      "Remove visual preferences?",
                      "Delete priority?",
                      "Remove blocks, pauses, schedules and intentions?",
                      "Erase all Quiet Home preferences and favorites? Android Home selection"
                          + " stays."
                    }
                    [i],
                "Confirm",
                () -> {
                  if (i == 0) {
                    put("hue", "");
                    put("weatherHue", "");
                  }
                  if (i == 0) for (String k : appearanceKeys) put(k, "");
                  if (i == 1) put("today", "");
                  if (i >= 2) {
                    SessionAlarm.clear(this);
                    Compatibility.stop(this);
                    Focus.clear(this);
                    put("mode", "compat");
                    put("strict", "");
                    p.edit()
                        .remove("eligible")
                        .remove("visiblePackages")
                        .remove("allUsage")
                        .apply();
                    if (Focus.service != null) Focus.service.disableSelf();
                  }
                  if (i == 2)
                    for (String k : p.getAll().keySet())
                      if (k.matches(
                          "(boot|elapsed)?(preset|weekly|skip|block|delay|timed|intent|pause|essential|cooldown|budget|friction|overlay).*"))
                        put(k, "");
                  if (i == 3) {
                    for (Habits.Item a : Habits.list(this)) a.cancel(this);
                    Habits.prefs(this).edit().clear().apply();
                    Practice.reset(this);
                    weather.clear();
                    p.edit().clear().apply();
                    Updates.schedule(this);
                  }
                  show(false);
                }));
  }

  void help() {
    Options o = new Options();
    o.add("Gestures", this::shortcuts);
    o.add(
        "Shortcuts",
        () ->
            menu(
                "Set Quiet Home as default, then use Add to Home screen in Chrome. Shortcuts saved"
                    + " by a previous launcher may need adding again. Hold a name to rename it.",
                "Done",
                () -> {}));
    o.add("Try a demo", this::demo);
    o.add(
        "Home and favorites",
        () ->
            menu(
                "Swipe left for apps. Tap ••• to pin. Hold a favorite on Home for actions, then"
                    + " use Move up and Move down.",
                "Done",
                () -> {}));
    o.add(
        "Organize",
        () ->
            menu(
                "Hold an app to rename, group or hide it. Search matches original names too."
                    + " Restore in Settings → Hidden apps.",
                "Done",
                () -> {}));
    o.add(
        "Focus",
        () ->
            menu(
                "Choose Quiet Home as default, then hold an app and select Launch rules. Enable"
                    + " Strict mode under Timers & focus to check external opens too.",
                "Done",
                () -> {}));
    o.add("Recovery", this::chooser);
    o.add("Skip", () -> {});
    o.showMenu("Offline help");
  }
}
