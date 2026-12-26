package app.quiethome.launcher;

import static org.junit.Assert.*;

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
  public void oneSwipeTransition() {
    home.put("SwipeLeft", "org.a/.Main");
    swipe(310, 20);
    assertEquals(1, home.launches);
    assertNotNull(home.reveal);
    assertNotNull(home.options);
    assertTrue((home.launched.getFlags() & Intent.FLAG_ACTIVITY_NO_ANIMATION) != 0);
    home.clearReveal();
    home.open("org.b/.Main");
    assertEquals(2, home.launches);
    assertNull(home.options);
    assertEquals(0, home.launched.getFlags() & Intent.FLAG_ACTIVITY_NO_ANIMATION);
  }

  @Test
  public void systemOnlyKeepsDrawerMotion() {
    home.put("systemSwipe", "1");
    home.put("SwipeRight", "org.a/.Main");
    swipe(20, 310);
    assertNull(home.reveal);
    assertEquals(1, home.launches);
    assertNull(home.options);
    assertEquals(0, home.launched.getFlags() & Intent.FLAG_ACTIVITY_NO_ANIMATION);
    swipe(310, 20);
    verifyDrawer();
  }

  @Test
  public void websiteSwipeSkipsTransition() {
    home.put("urlsite.test", "https://example.org/");
    home.apps.put("site.test", "Website");
    home.put("SwipeLeft", "site.test");
    swipe(310, 20);
    assertEquals(1, home.launches);
    assertEquals("https://example.org/", home.launched.getDataString());
    assertTrue((home.launched.getFlags() & Intent.FLAG_ACTIVITY_NO_ANIMATION) != 0);
  }

  @Test
  public void whatsappLaunchesOnReleaseWithoutSecondSlide() {
    String app = "com.whatsapp/.Main";
    home.apps.put(app, "WhatsApp");
    home.put("SwipeRight", app);
    long now = SystemClock.uptimeMillis();
    for (int action :
        new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP}) {
      assertEquals(0, home.launches);
      MotionEvent e =
          MotionEvent.obtain(
              now, now, action, action == MotionEvent.ACTION_DOWN ? 25 : 210, 360, 0);
      home.dispatchTouchEvent(e);
      e.recycle();
    }
    assertEquals(1, home.launches);
    assertEquals("com.whatsapp", home.launched.getComponent().getPackageName());
    assertNotNull(home.reveal);
    float position = home.reveal.getTranslationX();
    assertTrue(position < 0);
    settle();
    assertEquals(position, home.reveal.getTranslationX(), .01f);
    assertEquals(1, home.launches);
    home.clearReveal();
    assertEquals(0, home.body.getTranslationX(), .01f);
  }

  @Test
  public void androidOnlyOnRightDoesNotChangeLeft() {
    home.put("SwipeRight", "org.a/.Main");
    home.put("SwipeLeft", "org.b/.Main");
    home.put("androidOnly.SwipeRight", "1");
    swipe(20, 310);
    assertNull(home.options);
    assertNull(home.reveal);
    swipe(310, 20);
    assertEquals(2, home.launches);
    assertNotNull(home.options);
    assertNotNull(home.reveal);
  }
}
