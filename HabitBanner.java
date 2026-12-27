package app.quiethome.launcher;

import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.*;
import android.widget.*;
import java.util.Date;

final class HabitBanner extends LinearLayout {
  static final String OPTION = "habitBanners";
  static HabitBanner active;
  final WindowManager windows;
  final int habit;
  final Handler handler = new Handler(Looper.getMainLooper());
  final boolean motion;
  final Runnable timeout = () -> dismiss();
  boolean exiting;
  float down;

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  static void settings(Home h) {
    LinearLayout b = h.panel("Habit banners");
    boolean allowed = Settings.canDrawOverlays(h);
    h.txt(
        b,
        "A small reminder drops down for five seconds. Tap for habit options or swipe up to"
            + " dismiss. A copy stays in notifications.",
        16,
        h.muted);
    if (!h.usageReady()) h.tile(b, "Set up Compatibility mode", h::compatibilitySettings);
    if (!allowed)
      h.tile(
          b,
          "Allow display over other apps",
          () -> {
            try {
              h.startActivity(
                  new Intent(
                      Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                      android.net.Uri.parse("package:" + h.getPackageName())));
            } catch (RuntimeException e) {
              h.start(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            }
          });
    h.tile(
        b,
        "Habit banners  ·  " + h.state(OPTION),
        () -> {
          h.flip(OPTION);
          clear();
          settings(h);
        });
    h.tile(
        b,
        "Preview banner",
        () -> {
          clear();
          if (!show(h, null))
            h.toast("Allow display over other apps and unlock your phone, then try again.");
        });
    h.txt(
        b,
        "Scheduled banners need Compatibility mode and display permission. Notifications cover"
            + " locked screens and detected payment apps.",
        14,
        h.muted);
    h.button(b, "Back to habits", 16, h.accent, () -> Habits.show(h));
    h.present(b);
  }

  static void clear() {
    if (active != null) active.remove();
  }

  static boolean eligible(Compatibility s) {
    return s != null
        && !s.asleep
        && !s.locked
        && s.reminder == null
        && !s.current.isEmpty()
        && !Reminder.excluded(s.current)
        && "1".equals(s.prefs.getString(OPTION, ""));
  }

  static boolean show(Context c, Habits.Item item) {
    Compatibility s = Compatibility.running;
    if (active != null
        || !Settings.canDrawOverlays(c)
        || !c.getSystemService(PowerManager.class).isInteractive()
        || c.getSystemService(KeyguardManager.class).isKeyguardLocked()) return false;
    if (item != null
        && (!eligible(s)
            || !Compatibility.ready(s)
            || item.key.startsWith(s.current + "/")
            || c.getSystemService(NotificationManager.class).getCurrentInterruptionFilter()
                != NotificationManager.INTERRUPTION_FILTER_ALL)) return false;
    try {
      Display d =
          c.getSystemService(android.hardware.display.DisplayManager.class)
              .getDisplay(Display.DEFAULT_DISPLAY);
      Context w =
          c.createWindowContext(d, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
      HabitBanner v = new HabitBanner(w, item);
      int width =
          Math.min(v.dp(440), v.windows.getCurrentWindowMetrics().getBounds().width() - v.dp(24));
      WindowManager.LayoutParams p =
          new WindowManager.LayoutParams(
              width,
              -2,
              WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
              WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                  | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                  | WindowManager.LayoutParams.FLAG_SECURE,
              PixelFormat.TRANSLUCENT);
      p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
      p.y = v.dp(8);
      p.setFitInsetsTypes(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
      v.windows.addView(v, p);
      active = v;
      v.begin();
      return true;
    } catch (RuntimeException denied) {
      clear();
      return false;
    }
  }

  HabitBanner(Context c, Habits.Item item) {
    super(c);
    habit = item == null ? 0 : item.id;
    windows = c.getSystemService(WindowManager.class);
    SharedPreferences prefs = SessionAlarm.prefs(c);
    int accent = prefs.getInt("focusAccent", 0xffffae77);
    motion = !"1".equals(prefs.getString("still", "")) && ValueAnimator.areAnimatorsEnabled();
    setGravity(Gravity.CENTER_VERTICAL);
    setPadding(dp(14), dp(10), dp(16), dp(11));
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(0xff202124);
    bg.setStroke(dp(1), 0xff414245);
    bg.setCornerRadius(dp(22));
    setBackground(bg);
    setClipToOutline(true);
    addView(
        new View(c) {
          protected void onDraw(Canvas canvas) {
            Paint pen = new Paint(1);
            pen.setColor(accent);
            pen.setStrokeWidth(dp(2));
            pen.setStrokeCap(Paint.Cap.ROUND);
            canvas.translate(dp(14), dp(17));
            canvas.drawArc(-dp(7), -dp(7), dp(7), dp(7), 180, 180, true, pen);
            for (int i = 0; i < 5; i++) {
              canvas.drawLine(dp(10), 0, dp(12), 0, pen);
              canvas.rotate(-45);
            }
            canvas.rotate(225);
            canvas.drawLine(-dp(11), dp(4), dp(11), dp(4), pen);
          }
        },
        dp(30),
        dp(30));
    LinearLayout text = new LinearLayout(c);
    text.setOrientation(VERTICAL);
    text.setPadding(dp(10), 0, dp(8), 0);
    addView(text, new LayoutParams(0, -2, 1));
    String label = "Duolingo";
    if (item != null && Habits.offline(item.key)) label = "Offline activity";
    else if (item != null) {
      String pkg = item.key.split("/")[0];
      try {
        label =
            c.getPackageManager()
                .getApplicationInfo(pkg, 0)
                .loadLabel(c.getPackageManager())
                .toString();
      } catch (android.content.pm.PackageManager.NameNotFoundException e) {
        label = "Habit";
      }
    }
    line(text, item == null ? "Practice Spanish" : item.name, 17, Color.WHITE);
    Date date =
        item == null
            ? new Date()
            : Date.from(item.due.atZone(java.time.ZoneId.systemDefault()).toInstant());
    line(text, label + "  ·  " + DateFormat.getTimeFormat(c).format(date), 13, 0xffc4c5c7);
    line(this, habit == 0 ? "Preview" : "Open", 15, accent);
    View stripe = new View(c);
    stripe.setBackgroundColor(accent);
    stripe.setPivotX(0);
    getOverlay().add(stripe);
    int hold =
        Math.max(
            5000,
            c.getSystemService(AccessibilityManager.class)
                .getRecommendedTimeoutMillis(
                    5000,
                    AccessibilityManager.FLAG_CONTENT_TEXT
                        | AccessibilityManager.FLAG_CONTENT_CONTROLS));
    addOnLayoutChangeListener(
        (v, l, t, r, b, ol, ot, or, ob) ->
            stripe.layout(dp(18), b - t - dp(2), r - l - dp(18), b - t));
    if (motion) {
      setTranslationY(-dp(105));
      animate()
          .translationY(0)
          .setDuration(300)
          .setInterpolator(new DecelerateInterpolator())
          .start();
      stripe
          .animate()
          .scaleX(0)
          .setStartDelay(300)
          .setDuration(hold)
          .setInterpolator(new LinearInterpolator())
          .start();
    }
    duration = hold + (motion ? 300 : 0);
    setOnClickListener(
        v -> {
          if (exiting) return;
          remove();
          if (habit != 0)
            try {
              c.startActivity(
                  new Intent(c, Home.class)
                      .setAction(Habits.OPEN)
                      .putExtra("habit", habit)
                      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException ignored) {
            }
        });
  }

  final int duration;

  void begin() {
    handler.postDelayed(timeout, duration);
  }

  void line(LinearLayout parent, String s, int size, int color) {
    TextView t = new TextView(getContext());
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setSingleLine();
    t.setEllipsize(TextUtils.TruncateAt.END);
    parent.addView(t);
  }

  @Override
  public boolean onTouchEvent(MotionEvent e) {
    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) down = e.getRawY();
    if (e.getActionMasked() == MotionEvent.ACTION_MOVE && down - e.getRawY() > dp(16)) {
      dismiss();
      return true;
    }
    return exiting || super.onTouchEvent(e);
  }

  void dismiss() {
    if (exiting) return;
    exiting = true;
    if (!motion) {
      remove();
      return;
    }
    animate()
        .translationY(-getHeight())
        .setDuration(230)
        .setInterpolator(new AccelerateInterpolator())
        .withEndAction(this::remove)
        .start();
    handler.postDelayed(this::remove, 450);
  }

  void remove() {
    if (active != this) return;
    active = null;
    handler.removeCallbacksAndMessages(null);
    animate().cancel();
    try {
      windows.removeViewImmediate(this);
    } catch (RuntimeException ignored) {
    }
  }
}
