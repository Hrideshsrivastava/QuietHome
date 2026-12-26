package app.quiethome.launcher;

import static org.junit.Assert.*;

import android.os.*;
import android.view.*;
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
  }

  Home home;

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
}
