package app.quiethome.launcher;

import static org.junit.Assert.*;

import android.app.usage.UsageEvents.Event;
import android.content.Intent;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(
    sdk = {34, 35},
    manifest = Config.NONE,
    qualifiers = "w360dp-h800dp-mdpi")
public class DrawerTest {
  public static class TestHome extends Home {
    @Override
    void refresh() {}

    Intent launched;
    Bundle options;
    int launches;

    @Override
    public void startActivity(Intent intent, Bundle bundle) {
      launched = intent;
      options = bundle;
      launches++;
    }
  }

  TestHome home;

  @Before
  public void setup() {
    home = Robolectric.buildActivity(TestHome.class).setup().get();
    home.apps.put("org.a/.Main", "Alpha");
    home.apps.put("org.b/.Main", "Bravo");
    settle();
  }

  void settle() {
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(480));
  }

  void swipe(int start, int end) {
    long t = SystemClock.uptimeMillis();
    for (int i = 0; i <= 6; i++) {
      MotionEvent e =
          MotionEvent.obtain(
              t, t + i * 15, i == 0 ? 0 : i == 6 ? 1 : 2, start + (end - start) * i / 6f, 345, 0);
      home.dispatchTouchEvent(e);
      e.recycle();
    }
    settle();
  }

  void verifyDrawer() {
    assertTrue("Drawer did not stay open", home.drawer);
    assertFalse(home.inSettings);
    assertTrue(
        "Search is off screen",
        home.search.getHeight() > 0 && home.search.getBottom() <= home.body.getHeight());
    assertTrue("No space for apps", home.list.getHeight() > 100);
    assertEquals(2, home.list.getCount());
    assertTrue(home.list.getChildCount() > 0);
  }

  @Test
  public void directOpen() {
    home.show(true);
    settle();
    verifyDrawer();
    home.search.setText("brav");
    assertEquals(1, home.list.getCount());
  }

  @Test
  public void swipeNavigation() {
    assertTrue(home.motion());
    swipe(310, 20);
    verifyDrawer();
    swipe(310, 20);
    assertTrue(home.inSettings);
    swipe(20, 310);
    verifyDrawer();
    swipe(20, 310);
    assertFalse(home.drawer);
  }

  @Test
  public void shortDragCancels() {
    swipe(310, 280);
    assertFalse(home.drawer);
    assertNull(home.pull);
  }

  @Test
  public void sameNameApps() {
    String system = "com.android.mms/.Main", google = "com.google.android.apps.messaging/.Main";
    home.apps.put(system, "Messages");
    home.apps.put(google, "Messages");
    home.show(true);
    home.search.setText("messages");
    settle();
    assertEquals(2, home.list.getCount());
    assertEquals("Messages · System", home.drawerName(system));
    assertEquals("Messages · Google", home.drawerName(google));
    for (int i = 0; i < 2; i++) {
      LinearLayout group = (LinearLayout) home.list.getChildAt(i);
      LinearLayout row = (LinearLayout) group.getChildAt(1);
      TextView text = (TextView) row.getChildAt(0);
      assertEquals(home.drawerName(home.results.get(i)), text.getText().toString());
      assertEquals(1, text.getLineCount());
      assertEquals(
          row.getWidth(), text.getWidth() + text.getPaddingLeft() - text.getPaddingRight());
    }
    home.search.setText("google");
    assertEquals(1, home.list.getCount());
    assertEquals(google, home.results.get(0));
    home.rename(google, "Chat");
    home.filter();
    assertEquals("Chat", home.drawerName(google));
    assertEquals("Messages", home.drawerName(system));
  }

  @Test
  public void stableUnknownDuplicates() {
    home.apps.put("org.two/.Main", "Notes");
    home.apps.put("org.one/.Main", "Notes");
    home.show(true);
    assertEquals("Notes · App 1", home.drawerName("org.one/.Main"));
    assertEquals("Notes · App 2", home.drawerName("org.two/.Main"));
    assertEquals("Alpha", home.drawerName("org.a/.Main"));
  }

  @Test
  public void rightSwipeFinishesBeforeWhatsAppOpens() {
    String app = "com.whatsapp/.Main";
    home.apps.put(app, "WhatsApp");
    home.put("SwipeRight", app);
    home.put("systemSwipe", "1");
    home.put("androidOnly.SwipeRight", "1");
    long now = SystemClock.uptimeMillis();
    for (int action :
        new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP}) {
      MotionEvent e =
          MotionEvent.obtain(
              now, now, action, action == MotionEvent.ACTION_DOWN ? 25 : 210, 360, 0);
      home.dispatchTouchEvent(e);
      e.recycle();
    }
    assertEquals(0, home.launches);
    assertNotNull(home.reveal);
    assertTrue(home.reveal.getTranslationX() < 0);
    settle();
    assertEquals(0, home.reveal.getTranslationX(), .01f);
    assertEquals(1, home.launches);
    assertEquals("com.whatsapp", home.launched.getComponent().getPackageName());
    assertNotNull(home.options);
    assertEquals(0, home.launched.getFlags() & Intent.FLAG_ACTIVITY_NO_ANIMATION);
  }

  @Test
  public void websiteSwipeFinishesAndTapStaysNormal() {
    home.put("urlsite.test", "https://example.org/");
    home.apps.put("site.test", "Website");
    home.put("SwipeLeft", "site.test");
    swipe(310, 20);
    assertEquals(1, home.launches);
    assertEquals("https://example.org/", home.launched.getDataString());
    assertNotNull(home.options);
    home.clearReveal();
    home.open("org.a/.Main");
    assertEquals(2, home.launches);
    assertNull(home.options);
  }

  @Test
  public void defaultAndFallback() {
    assertTrue(home.compat());
    assertFalse(home.on("strict"));
    assertFalse(home.foregroundApp("org.a/.Main"));
    home.compatibilitySettings();
    assertTrue(home.dialog.isShowing());
    home.close();
    home.selectMode("elapsed");
    assertFalse(home.compat());
    home.selectMode("strict");
    assertTrue(home.on("strict"));
    assertFalse(home.compat());
    home.selectMode("compat");
    assertTrue(home.compat());
    assertFalse(home.on("strict"));
  }

  @Test
  public void usageEventsPauseAndResumeIndependently() {
    Compatibility tracker = Robolectric.buildService(Compatibility.class).create().get();
    tracker
        .prefs
        .edit()
        .putStringSet(
            "eligible", new java.util.HashSet<>(java.util.Arrays.asList("org.a", "org.b")))
        .apply();
    home.put("timedorg.a", "1");
    home.put("timedorg.b", "1");
    tracker.data.edit().putLong("leftorg.a", 60000).putLong("leftorg.b", 30000).apply();
    long t = tracker.accounted;
    tracker.asleep = tracker.locked = false;
    tracker.event(Event.ACTIVITY_RESUMED, "org.a", t);
    tracker.event(Event.ACTIVITY_PAUSED, "org.a", t + 10000);
    tracker.event(Event.ACTIVITY_RESUMED, "org.b", t + 11000);
    tracker.event(Event.SCREEN_NON_INTERACTIVE, null, t + 16000);
    tracker.event(Event.KEYGUARD_SHOWN, null, t + 17000);
    tracker.event(Event.SCREEN_INTERACTIVE, null, t + 31000);
    tracker.event(Event.KEYGUARD_HIDDEN, null, t + 34000);
    tracker.event(Event.ACTIVITY_RESUMED, "org.a", t + 39000);
    tracker.advance(t + 42000);
    assertEquals(47000, tracker.data.getLong("leftorg.a", 0));
    assertEquals(20000, tracker.data.getLong("leftorg.b", 0));
    tracker.event(Event.ACTIVITY_RESUMED, "unrelated", t + 42000);
    tracker.advance(t + 52000);
    assertFalse(tracker.data.contains("usedunrelated"));
    assertEquals(47000, tracker.data.getLong("leftorg.a", 0));
    tracker.onDestroy();
  }

  @Test
  public void usageLimitsAndExternalOpen() {
    Compatibility tracker = Robolectric.buildService(Compatibility.class).create().get();
    tracker.prefs.edit().putStringSet("eligible", java.util.Collections.singleton("org.a")).apply();
    home.put("timedorg.a", "1");
    tracker.asleep = tracker.locked = false;
    long t = tracker.accounted;
    tracker.event(Event.ACTIVITY_RESUMED, "org.a", t);
    tracker.notifyLimit();
    assertEquals("Choose a session length", tracker.lastAlert);
    assertEquals(0, home.launches);
    tracker.grant("org.b", 5);
    assertFalse(tracker.data.contains("leftorg.b"));
    tracker.grant("org.a", 5);
    assertEquals(300000, tracker.data.getLong("leftorg.a", 0));
    assertEquals(0, home.launches);
    tracker.accounted = t;
    tracker.data.edit().putLong("usedorg.a", 0).apply();
    tracker.data.edit().putLong("leftorg.a", 5000).apply();
    tracker.advance(t + 6000);
    tracker.notifyLimit();
    assertEquals(0, tracker.data.getLong("leftorg.a", -1));
    assertEquals("Time is up", tracker.lastAlert);
    home.put("budgetorg.a", "1");
    tracker.advance(t + 61000);
    tracker.notifyLimit();
    assertEquals("Daily limit reached", tracker.lastAlert);
    home.put("essentialorg.a", "1");
    tracker.advance(t + 91000);
    assertEquals(61000, tracker.data.getLong("usedorg.a", 0));
    tracker.onDestroy();
  }

  @Test
  public void migrationKeepsTimersButDoesNotActivateAccessibility() {
    home.p.edit().remove("mode").putString("strict", "1").putString("budgetorg.a", "30").apply();
    Focus.data(home).edit().putLong("leftorg.a", 45678).apply();
    TestHome upgraded = Robolectric.buildActivity(TestHome.class).setup().get();
    assertTrue(upgraded.compat());
    assertFalse(upgraded.on("strict"));
    assertEquals(45678, Focus.data(upgraded).getLong("leftorg.a", 0));
    assertEquals(30, upgraded.number("budgetorg.a"));
    upgraded.selectMode("elapsed");
    TestHome again = Robolectric.buildActivity(TestHome.class).setup().get();
    assertFalse(again.compat());
  }

  Compatibility reminderService() {
    Compatibility tracker = Robolectric.buildService(Compatibility.class).create().get();
    tracker.prefs.edit().putStringSet("eligible", java.util.Collections.singleton("org.a")).apply();
    home.put("timedorg.a", "1");
    home.put("overlay", "1");
    home.put("overlay:org.a", "1");
    tracker.asleep = tracker.locked = false;
    tracker.change("org.a");
    tracker.data.edit().putLong("leftorg.a", 0).apply();
    org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
    return tracker;
  }

  @Test
  public void overlayOptInAndFallback() {
    Compatibility tracker = reminderService();
    home.put("overlay:org.a", "");
    tracker.notifyLimit();
    assertNull(tracker.reminder);
    assertEquals("Time is up", tracker.lastAlert);
    home.put("overlay:org.a", "1");
    tracker.notifyLimit();
    assertNotNull(tracker.reminder);
    assertEquals("", tracker.lastAlert);
    org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false);
    tracker.notifyLimit();
    assertNull(tracker.reminder);
    assertEquals("Time is up", tracker.lastAlert);
    tracker.onDestroy();
  }

  @Test
  public void overlaySessionActions() {
    Compatibility tracker = reminderService();
    tracker.notifyLimit();
    Reminder first = tracker.reminder;
    assertNotNull(first);
    settle();
    assertTrue(first.isAttachedToWindow());
    assertEquals(
        android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        ((WindowManager.LayoutParams) first.getLayoutParams()).type);
    tracker.advance(tracker.accounted + 5000);
    assertEquals(0, tracker.data.getLong("usedorg.a", 0));
    TextView extension = labelIn(first, "+5 min");
    assertFalse(extension.isShown());
    labelIn(first, "More options  ▾").performClick();
    settle();
    assertTrue(extension.isShown());
    extension.performClick();
    assertEquals(300000, tracker.data.getLong("leftorg.a", 0));
    assertNull(tracker.reminder);
    tracker.advance(tracker.accounted + 300001);
    tracker.notifyLimit();
    assertNotNull(tracker.reminder);
    tracker.extend(first, 10, false);
    assertEquals(0, tracker.data.getLong("leftorg.a", -1));
    tracker.extend(tracker.reminder, 5, true);
    assertEquals(300000, tracker.override);
    tracker.change("com.google.android.apps.nbu.paisa.user");
    assertEquals(0, tracker.override);
    tracker.onDestroy();
  }

  @Test
  public void overlayClearsOnSwitchAndLock() {
    Compatibility tracker = reminderService();
    tracker.notifyLimit();
    assertNotNull(tracker.reminder);
    tracker.event(
        Event.ACTIVITY_RESUMED, "com.google.android.apps.nbu.paisa.user", tracker.accounted + 100);
    assertNull(tracker.reminder);
    assertTrue(Reminder.excluded("com.google.android.apps.nbu.paisa.user"));
    assertTrue(Reminder.excluded("com.phonepe.app"));
    tracker.change("org.a");
    tracker.notifyLimit();
    assertNotNull(tracker.reminder);
    tracker.event(Event.KEYGUARD_SHOWN, null, tracker.accounted + 200);
    assertNull(tracker.reminder);
    tracker.event(Event.KEYGUARD_HIDDEN, null, tracker.accounted + 300);
    tracker.notifyLimit();
    assertNotNull(tracker.reminder);
    tracker.onDestroy();
    assertNull(tracker.reminder);
  }

  TextView labelIn(View v, String name) {
    if (v instanceof TextView && ((TextView) v).getText().toString().equals(name))
      return (TextView) v;
    if (v instanceof ViewGroup) {
      ViewGroup parent = (ViewGroup) v;
      for (int i = 0; i < parent.getChildCount(); i++) {
        TextView t = labelIn(parent.getChildAt(i), name);
        if (t != null) return t;
      }
    }
    return null;
  }

  @Test
  public void overlayBlockAndLeave() {
    Compatibility tracker = reminderService();
    tracker.notifyLimit();
    settle();
    Reminder sheet = tracker.reminder;
    labelIn(sheet, "Block for…").performClick();
    labelIn(sheet, "30 min").performClick();
    assertTrue(tracker.future("blockorg.a"));
    assertNull(tracker.reminder);
    assertFalse(tracker.data.contains("leftorg.a"));
    assertEquals(
        Home.class.getName(),
        Shadows.shadowOf(tracker).getNextStartedActivity().getComponent().getClassName());
    tracker.onDestroy();
  }

  @Test
  public void habitScheduleAndExit() {
    Habits.Item a = new Habits.Item("org.a/.Main", "Practice");
    a.days = 1;
    java.time.LocalDateTime monday = java.time.LocalDateTime.parse("2026-01-05T08:00");
    assertEquals(monday, a.next(monday.minusMinutes(1)));
    assertEquals(monday.plusWeeks(1), a.next(monday));
    a.save(home, java.time.LocalDateTime.now().minusMinutes(1));
    new Habits().onReceive(home, new Intent().putExtra("habit", a.id));
    long now = System.currentTimeMillis();
    Habits.foreground(home, "org.a", now);
    Habits.foreground(home, "com.android.systemui", now);
    Habits.foreground(home, "org.a", now);
    assertEquals("using", Habits.list(home).get(0).state);
    Habits.foreground(home, "org.b", now);
    assertEquals("review", Habits.list(home).get(0).state);
    Habits.resume(home);
    settle();
    assertTrue(home.dialog.isShowing());
    Habits.later(home, a, java.time.LocalDateTime.now().plusHours(1));
    settle();
    a.save(home, java.time.LocalDateTime.now().plusDays(1));
    Habits.foreground(home, "org.a", System.currentTimeMillis());
    assertEquals("", Habits.list(home).get(0).state);
    assertEquals(1, Habits.list(home).get(0).days);
    a.delete(home);
    assertTrue(Habits.list(home).isEmpty());
  }

  @Test
  public void habitCompletionAndAnalytics() {
    java.time.LocalDate today = java.time.LocalDate.now();
    Habits.Item a = new Habits.Item("org.a/.Main", "Read");
    a.save(home, today.atStartOfDay());
    Habits.show(home);
    settle();
    a.complete(home);
    assertEquals(today.plusDays(1).atTime(8, 0), Habits.list(home).get(0).due);
    assertEquals(1, Habits.prefs(home).getInt("done" + today, 0));
    android.content.SharedPreferences p = Focus.data(home);
    p.edit()
        .putString("dayorg.a", today.minusDays(7).toString())
        .putLong("usedorg.a", 600000)
        .apply();
    Analytics.archive(p, "org.a", today);
    p.edit().putString("dayorg.a", today.toString()).putLong("usedorg.a", 120000).apply();
    assertEquals(600000, Analytics.usage(p, "org.a", today.minusDays(7)));
    assertEquals(120000, Analytics.usage(p, "org.a", today));
    Analytics.show(home);
    settle();
    Analytics.detail(home, a.key);
    settle();
    assertTrue(home.dashboardDetail);
    assertTrue(home.dialog == null || !home.dialog.isShowing());
    Focus.clear(home);
    assertEquals(0, Analytics.usage(p, "org.a", today.minusDays(7)));
  }

  @Test
  public void bannerPermissionAndExpiry() {
    org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false);
    assertFalse(HabitBanner.show(home, null));
    org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
    assertTrue(HabitBanner.show(home, null));
    assertFalse(HabitBanner.show(home, null));
    // Robolectric advances virtual time during animation frames. Measure actual
    // attachment time instead of sampling between two animation frames.
    long start = SystemClock.uptimeMillis();
    long[] elapsed = {0};
    HabitBanner.active.addOnAttachStateChangeListener(
        new View.OnAttachStateChangeListener() {
          public void onViewAttachedToWindow(View v) {}

          public void onViewDetachedFromWindow(View v) {
            elapsed[0] = SystemClock.uptimeMillis() - start;
          }
        });
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7));
    assertTrue("visible ms " + elapsed[0], elapsed[0] >= 5000 && elapsed[0] <= 6500);
    assertNull(HabitBanner.active);
  }

  @Test
  public void bannerPrivacyAndDismiss() {
    Compatibility s = reminderService();
    assertFalse(HabitBanner.eligible(s));
    home.put(HabitBanner.OPTION, "1");
    assertTrue(HabitBanner.eligible(s));
    s.change("com.google.android.apps.nbu.paisa.user");
    assertFalse(HabitBanner.eligible(s));
    s.change("org.b");
    s.locked = true;
    assertFalse(HabitBanner.eligible(s));
    home.put("still", "1");
    assertTrue(HabitBanner.show(home, null));
    HabitBanner.active.dismiss();
    assertNull(HabitBanner.active);
  }

  @Test
  public void scheduledBannerUsesQuietChannel() {
    Compatibility s = reminderService();
    Compatibility.running = s;
    try {
      home.put("active", "1");
      home.put(HabitBanner.OPTION, "1");
      Shadows.shadowOf(s.getSystemService(android.app.role.RoleManager.class))
          .addHeldRole(android.app.role.RoleManager.ROLE_HOME);
      Shadows.shadowOf(s.getSystemService(android.app.AppOpsManager.class))
          .setMode(
              android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
              android.os.Process.myUid(),
              s.getPackageName(),
              android.app.AppOpsManager.MODE_ALLOWED);
      android.app.NotificationManager nm =
          home.getSystemService(android.app.NotificationManager.class);
      Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true);
      nm.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALL);
      assertTrue(Compatibility.ready(s));
      Habits.Item a = new Habits.Item("org.b/.Main", "Read");
      a.save(home, java.time.LocalDateTime.now().minusMinutes(1));
      new Habits().onReceive(home, new Intent().putExtra("habit", a.id));
      assertNotNull(HabitBanner.active);
      assertEquals(
          "habit_copies",
          Shadows.shadowOf(nm).getNotification(Habits.CHANNEL, a.id).getChannelId());
      s.change("com.phonepe.app");
      assertNull(HabitBanner.active);
      a.notifyUser(home, true);
      assertNull(HabitBanner.active);
      assertEquals(
          Habits.CHANNEL,
          Shadows.shadowOf(nm).getNotification(Habits.CHANNEL, a.id).getChannelId());
    } finally {
      HabitBanner.clear();
      Compatibility.running = null;
    }
  }

  TextView findText(View v, String prefix) {
    if (v instanceof TextView && ((TextView) v).getText().toString().startsWith(prefix))
      return (TextView) v;
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) v;
      for (int i = 0; i < g.getChildCount(); i++) {
        TextView result = findText(g.getChildAt(i), prefix);
        if (result != null) return result;
      }
    }
    return null;
  }

  @Test
  public void dashboardSwipeAndTabs() {
    home.show(true, "Settings");
    settle();
    swipe(310, 288);
    assertTrue(home.inSettings);
    swipe(310, 20);
    assertTrue(home.dashboard);
    assertFalse(home.analyticsTab);
    assertNotNull(findText(home.body, "Today"));
    findText(home.body, "Analytics").performClick();
    settle();
    assertTrue(home.analyticsTab);
    assertTrue(findText(home.body, "Habits done").getHeight() > 0);
    assertTrue(home.dialog == null || !home.dialog.isShowing());
    swipe(20, 310);
    assertTrue(home.inSettings);
    home.put("still", "1");
    swipe(310, 20);
    assertTrue(home.dashboard);
    swipe(20, 310);
    assertTrue(home.inSettings);
  }

  @Test
  public void linkAndShortcutHabits() {
    String site = "site.demo/link",
        pin = "com.android.chrome/@abc",
        pwa = "org.chromium.webapk.demo/.Main";
    home.apps.put(site, "Planner");
    home.apps.put(pin, "Journal");
    home.websites.put(pin, null);
    home.apps.put(pwa, "Study");
    home.put("url" + site, "https://example.org/planner");
    Habits.show(home);
    settle();
    findText(home.body, "＋  Add habit").performClick();
    settle();
    View picker = home.dialog.getWindow().getDecorView();
    assertNotNull(findText(picker, "Journal"));
    assertNotNull(findText(picker, "Study"));
    findText(picker, "Planner").performClick();
    settle();
    assertTrue(home.dashboardDetail);
    assertNotNull(findText(home.body, "Save schedule"));
    Habits.Item a = new Habits.Item(site, "Plan"), b = new Habits.Item(pin, "Write");
    a.save(home, java.time.LocalDateTime.now().minusHours(1));
    b.save(home, java.time.LocalDateTime.now().minusMinutes(1));
    Habits.foreground(home, "com.android.chrome", System.currentTimeMillis());
    assertEquals("", new Habits.Item(Habits.prefs(home), b.id).state);
    home.launchApp(site, 0, null);
    assertEquals("https://example.org/planner", home.launched.getDataString());
    Habits.foreground(home, "com.android.chrome", System.currentTimeMillis());
    assertEquals("using", new Habits.Item(Habits.prefs(home), a.id).state);
    Habits.resume(home);
    assertEquals("review", new Habits.Item(Habits.prefs(home), a.id).state);
    Habits.launched(home, pin);
    assertEquals("using", new Habits.Item(Habits.prefs(home), b.id).state);
  }

  @Test
  public void offlineHabitAndStopwatch() {
    Habits.show(home);
    settle();
    findText(home.body, "＋  Add habit").performClick();
    settle();
    findText(home.dialog.getWindow().getDecorView(), "＋  Offline activity").performClick();
    settle();
    findText(home.dialog.getWindow().getDecorView(), "Exercise").performClick();
    settle();
    findText(home.body, "Save schedule").performClick();
    settle();
    Habits.Item a = Habits.list(home).get(0);
    assertTrue(Habits.offline(a.key));
    assertEquals("Exercise", a.name);
    a.save(home, java.time.LocalDateTime.now().minusMinutes(1));
    Habits.detail(home, a);
    settle();
    findText(home.dialog.getWindow().getDecorView(), "Stopwatch").performClick();
    settle();
    findText(home.body, "Start Stopwatch").performClick();
    settle();
    findText(home.body, "Pause").performClick();
    settle();
    long saved = Practice.elapsed(home);
    assertTrue(saved > 0);
    settle();
    assertEquals(saved, Practice.elapsed(home));
    findText(home.body, "Resume").performClick();
    settle();
    assertTrue(Practice.elapsed(home) > saved);
    findText(home.body, "Finish & mark habit done").performClick();
    settle();
    assertTrue(Practice.mode(home).isEmpty());
    Analytics.show(home);
    settle();
    assertTrue(findText(home.body, "Exercise").getText().toString().contains("1 done"));
  }

  @Test
  public void focusExpiresOnceAndBreakIsSeparate() {
    Practice.start(home, Practice.FOCUS, "Study", 0, 1000);
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
    Practice.reconcile(home);
    Practice.reconcile(home);
    assertTrue(Practice.finished(home));
    assertEquals(1000, Practice.elapsed(home));
    String day = java.time.LocalDate.now().toString();
    assertEquals(1, Practice.data(home).getInt("round" + day, 0));
    assertEquals(1000, Practice.data(home).getLong("log" + day + "|Pomodoro|Study", 0));
    Practice.start(home, Practice.BREAK, "Study", 0, 1000);
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
    Practice.reconcile(home);
    assertEquals(1, Practice.data(home).getInt("round" + day, 0));
    assertEquals(1000, Practice.data(home).getLong("log" + day + "|Break|Study", 0));
    Practice.reset(home);
    assertTrue(Practice.data(home).getAll().isEmpty());
  }

  @Test
  public void stopwatchSpansMidnight() {
    java.util.Map<String, Long> parts = new java.util.HashMap<>();
    long midnight =
        java.time.LocalDate.parse("2026-08-02")
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli();
    Practice.split(parts, midnight - 90000, 120000, Practice.WATCH, "Walk");
    assertEquals(Long.valueOf(90000), parts.get("log2026-08-01|Stopwatch|Walk"));
    assertEquals(Long.valueOf(30000), parts.get("log2026-08-02|Stopwatch|Walk"));
  }

  @Test
  public void optionalAnalyticsNeverAddsALimit() {
    Compatibility s = reminderService();
    home.put("timedorg.a", "0");
    home.put("allUsage", "");
    assertFalse(s.tracked());
    home.put("allUsage", "1");
    assertFalse(s.tracked());
    home.p.edit().putStringSet("visiblePackages", java.util.Collections.singleton("org.a")).apply();
    assertTrue(s.tracked());
    s.notifyLimit();
    assertNull(s.reminder);
    assertEquals("", s.lastAlert);
    home.put("essentialorg.a", "1");
    assertFalse(s.tracked());
  }

  @Test
  public void weatherAccentCanBeRestored() {
    home.put("hue", "Mint");
    home.put("skyManual", "3");
    home.show(false);
    settle();
    int mint = home.accent;
    home.palette();
    findText(home.dialog.getWindow().getDecorView(), "●     Follow weather").performClick();
    settle();
    assertTrue(home.on("weatherHue"));
    assertNotEquals(mint, home.accent);
    assertEquals(home.weather.new Light().color(), home.accent);
    assertEquals(home.accent, home.p.getInt("focusAccent", 0));
    assertEquals("", home.get("coords"));
    int rain = home.accent;
    home.put("skyManual", "4");
    home.refreshAccent();
    settle();
    assertNotEquals(rain, home.accent);
    home.palette();
    findText(home.dialog.getWindow().getDecorView(), "●     Follow weather").performClick();
    settle();
    assertEquals(mint, home.accent);
  }

  @Test
  public void weatherAccentCoversThemeAndWeather() {
    for (boolean paper : new boolean[] {true, false}) {
      for (int sky = 0; sky < Sky.NAMES.length; sky++) {
        int day = Sky.accent(sky, 720, 360, 1080, false, paper),
            night = Sky.accent(sky, 1280, 360, 1080, true, paper);
        assertNotEquals(day, night);
        for (int tone : new int[] {day, night}) {
          double l = android.graphics.Color.luminance(tone) + .05;
          double bg = android.graphics.Color.luminance(paper ? 0xfff8f5ec : 0xff202224) + .05;
          assertTrue(Math.max(bg / l, l / bg) >= 4.5);
        }
      }
      assertNotEquals(
          Sky.accent(0, 370, 360, 1080, false, paper),
          Sky.accent(0, 1070, 360, 1080, false, paper));
    }
  }
}
