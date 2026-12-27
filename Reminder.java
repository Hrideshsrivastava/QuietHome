package app.quiethome.launcher;

import static app.quiethome.launcher.Schedule.Gate;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** An explicitly branded, non-input timer screen. No access to the app underneath. */
final class Reminder extends FrameLayout {
  static boolean excluded(String id) {
    String name = id.toLowerCase(Locale.ROOT);
    return name.equals("com.google.android.apps.nbu.paisa.user")
        || name.equals("com.google.android.apps.walletnfcrel")
        || name.equals("com.google.android.apps.gmoney")
        || name.equals("net.one97.paytm")
        || name.equals("com.phonepe.app")
        || name.equals("in.org.npci.upiapp")
        || name.equals("com.dreamplug.androidapp")
        || name.contains("bank")
        || name.contains("wallet")
        || name.contains("gpay")
        || name.contains("payment")
        || name.contains(".upi")
        || name.contains(".pay")
        || name.startsWith("com.android.")
        || name.equals("android");
  }

  final String id;
  final Gate gate;
  final Compatibility service;
  final int accent;
  final ScrollView scroll;
  final LinearLayout page;

  Reminder(Context context, Compatibility service, String id, Gate gate) {
    super(context);
    this.service = service;
    this.id = id;
    this.gate = gate;
    accent = Scene.mix(service.prefs.getInt("focusAccent", 0xffffa66e), Color.WHITE, .25f);
    setBackgroundColor(0xff0d0f10);
    setFilterTouchesWhenObscured(true);
    scroll = new ScrollView(context);
    addView(scroll, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
    page = new LinearLayout(context);
    page.setOrientation(LinearLayout.VERTICAL);
    page.setPadding(dp(24), dp(40), dp(24), dp(40));
    scroll.addView(page);
    String name = id;
    try {
      name =
          context
              .getPackageManager()
              .getApplicationLabel(context.getPackageManager().getApplicationInfo(id, 0))
              .toString();
    } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
    }
    text(page, "Quiet Home", 15, accent);
    TextView title =
        text(
            page,
            gate == Gate.CHOOSE
                ? "How long do you need?"
                : gate == Gate.BUDGET
                    ? "Daily limit reached"
                    : gate == Gate.BLOCK ? "App blocked" : "Time is up",
            30,
            Color.WHITE);
    title.setTypeface(Typeface.create("sans-serif-light", 0));
    text(page, name, 20, Color.LTGRAY).setMaxLines(2);
    if (gate == Gate.CHOOSE) {
      text(page, "Minutes in this app", 15, Color.LTGRAY);
      choices(page, new int[] {1, 5, 10, 15, 30}, false);
    }
    TextView leave = action(page, "Leave app", () -> service.goHome(this, 0));
    leave.setTextColor(0xff101112);
    leave.setBackground(pill(accent));
    if (gate != Gate.BLOCK) {
      LinearLayout blocks = new LinearLayout(context);
      action(page, "Block for…", () -> toggle(blocks));
      page.addView(blocks);
      blocks.setVisibility(GONE);
      for (int min : new int[] {15, 30, 60})
        action(blocks, min + " min", () -> service.goHome(this, min));
    }
    LinearLayout extra = new LinearLayout(context);
    extra.setOrientation(LinearLayout.VERTICAL);
    TextView more = action(page, "More options  ▾", () -> toggle(extra));
    more.setTextSize(15);
    more.setTextColor(Color.LTGRAY);
    extra.setVisibility(GONE);
    page.addView(extra);
    if (gate == Gate.EXPIRED) {
      long cool = service.data.getLong("cool" + id, 0);
      if (cool > System.currentTimeMillis())
        text(
            extra,
            "Cooling down until "
                + android.text.format.DateFormat.getTimeFormat(context).format(new Date(cool)),
            15,
            Color.LTGRAY);
      else choices(extra, new int[] {1, 5, 10}, true);
    }
    action(extra, "Override once  ·  5 min", () -> service.extend(this, 5, true));
    action(extra, "Use notifications for this app", () -> service.notificationsOnly(this));
    if (!service.get("still").equals("1")
        && android.animation.ValueAnimator.areAnimatorsEnabled()) {
      page.setTranslationY(dp(14));
      page.setAlpha(.45f);
      page.animate().translationY(0).alpha(1).setDuration(190).start();
    }
  }

  void toggle(View group) {
    group.setVisibility(group.getVisibility() == GONE ? VISIBLE : GONE);
    if (group.getVisibility() == VISIBLE) scroll.post(() -> scroll.fullScroll(FOCUS_DOWN));
  }

  void choices(LinearLayout parent, int[] values, boolean add) {
    LinearLayout row = new LinearLayout(getContext());
    parent.addView(row);
    for (int n : values)
      action(row, add ? "+" + n + " min" : "" + n, () -> service.extend(this, n, false))
          .setContentDescription((add ? "Add " : "") + n + " minutes");
  }

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  TextView text(LinearLayout parent, String value, int size, int color) {
    TextView v = new TextView(getContext());
    v.setGravity(Gravity.CENTER);
    v.setTextSize(size);
    v.setTextColor(color);
    v.setText(value);
    v.setPadding(dp(3), dp(9), dp(3), dp(9));
    boolean horizontal = parent.getOrientation() == LinearLayout.HORIZONTAL;
    LinearLayout.LayoutParams params =
        new LinearLayout.LayoutParams(horizontal ? 0 : -1, -2, horizontal ? 1 : 0);
    params.setMargins(dp(2), dp(3), dp(2), dp(3));
    parent.addView(v, params);
    return v;
  }

  Drawable pill(int color) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(26));
    return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff), d, null);
  }

  TextView action(LinearLayout parent, String value, Runnable r) {
    TextView v = text(parent, value, 17, Color.WHITE);
    v.setMinHeight(dp(50));
    v.setFocusable(true);
    v.setBackground(pill(0xff202224));
    v.setOnClickListener(x -> r.run());
    return v;
  }
}
