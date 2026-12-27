package app.quiethome.launcher;

import android.content.ComponentName;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

final class Dashboard {
  static void page(Home h, LinearLayout page, boolean stats) {
    LinearLayout nav = h.box(true);
    page.addView(nav);
    h.navButton(nav, "Settings", h.ink, () -> h.show(true, "ReturnSettings"), true);
    nav.addView(new Space(h), new LinearLayout.LayoutParams(0, 0, 1));
    h.navButton(nav, "Home", h.ink, () -> h.show(false), false);
    LinearLayout tabs = h.box(true);
    page.addView(tabs);
    LinearLayout line = h.box(true);
    page.addView(line, -1, h.dp(2));
    ScrollView scroll = new ScrollView(h);
    scroll.setVerticalScrollBarEnabled(false);
    h.flex(page, scroll);
    for (boolean tab : new boolean[] {false, true}) {
      TextView t =
          h.button(
              tabs,
              tab ? "Analytics" : "Habits",
              18,
              tab == stats ? h.accent : h.ink,
              () -> {
                if (tab == h.analyticsTab && !h.dashboardDetail) {
                  scroll.smoothScrollTo(0, 0);
                  return;
                }
                h.openDashboard(tab);
                if (h.motion()) {
                  View content = h.body.getChildAt(3);
                  content.setAlpha(.5f);
                  content.setTranslationX(h.dp(tab ? 22 : -22));
                  content.animate().alpha(1).translationX(0).setDuration(190).start();
                }
              });
      t.setSelected(tab == stats);
      t.setTypeface(Typeface.DEFAULT, tab == stats ? Typeface.BOLD : Typeface.NORMAL);
      View segment = new View(h);
      segment.setBackgroundColor(tab == stats ? h.accent : h.surface());
      line.addView(segment, new LinearLayout.LayoutParams(0, -2, 1));
    }
    LinearLayout b = h.box(false);
    b.setGravity(Gravity.TOP);
    b.setPadding(0, h.dp(14), 0, h.dp(24));
    scroll.addView(b);
    if (stats) Analytics.content(h, b);
    else habits(h, b);
  }

  static void edit(Home h, LinearLayout b) {
    if (!h.dashboard) {
      h.present(b);
      return;
    }
    h.dashboardDetail = true;
    ScrollView sc = (ScrollView) h.body.getChildAt(3);
    sc.removeAllViews();
    b.setPadding(0, h.dp(12), 0, h.dp(20));
    sc.addView(b);
    sc.scrollTo(0, 0);
    h.button(
            b,
            h.analyticsTab ? "Back to analytics" : "Back to habits",
            16,
            h.accent,
            () -> h.openDashboard(h.analyticsTab))
        .setGravity(17);
  }

  static TextView text(Home h, LinearLayout b, String label, int size, int color, boolean bold) {
    TextView t = h.txt(b, label, size, color);
    t.setPadding(0, h.dp(2), 0, h.dp(2));
    if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    return t;
  }

  static void space(Home h, LinearLayout b, int n) {
    b.addView(new Space(h), h.dp(n), h.dp(n));
  }

  static void headline(Home h, LinearLayout b, String title) {
    text(h, b, title, 30, h.ink, true);
    space(h, b, 8);
  }

  static void outline(Home h, LinearLayout b, String label, Runnable action) {
    space(h, b, 14);
    TextView t = h.button(b, label, 18, h.accent, action);
    t.setGravity(Gravity.CENTER);
    GradientDrawable bg = h.round(h.bg, 17);
    bg.setStroke(h.dp(1), h.accent);
    t.setBackground(bg);
    t.setMinHeight(h.dp(54));
    t.setTypeface(Typeface.create("sans-serif-medium", 0));
  }

  static void habits(Home h, LinearLayout b) {
    LocalDate today = LocalDate.now();
    int done = Habits.prefs(h).getInt("done" + today, 0), total = done;
    List<Habits.Item> current = new ArrayList<>(), future = new ArrayList<>();
    for (Habits.Item a : Habits.list(h)) {
      if (!a.due.toLocalDate().isAfter(today)) {
        current.add(a);
        total++;
      } else if (today.toString().equals(Habits.prefs(h).getString("last" + a.id, "")))
        current.add(a);
      else future.add(a);
    }
    headline(h, b, "Today");
    text(
        h,
        b,
        total == 0 ? "No habits due today" : done + " of " + total + " done",
        16,
        h.ink,
        false);
    space(h, b, 9);
    Analytics.bar(h, b, done, total);
    Practice.shortcuts(h, b);
    space(h, b, 14);
    if (current.isEmpty() && future.isEmpty()) {
      h.txt(b, "Start a routine with an offline activity, an app or a saved link.", 16, h.muted);
    }
    current.sort(
        Comparator.comparing(
            a -> a.due.toLocalDate().isAfter(today) ? a.time : a.due.toLocalTime()));
    timeline(h, b, current, true);
    if (!future.isEmpty()) {
      text(h, b, "Upcoming", 21, h.ink, true);
      timeline(h, b, future, false);
    }
    outline(
        h,
        b,
        "＋  Add habit",
        () ->
            Habits.pick(
                h,
                k -> {
                  if (k.equals("offline:custom"))
                    h.ask(
                        "Activity name",
                        "",
                        48,
                        name -> {
                          if (!name.isEmpty()) Habits.edit(h, new Habits.Item(k, name));
                        });
                  else
                    Habits.edit(
                        h, new Habits.Item(k, Habits.offline(k) ? Habits.activity(k) : h.label(k)));
                }));
    h.button(b, "Habit banners", 16, h.muted, () -> HabitBanner.settings(h)).setGravity(17);
    if (!h.getSystemService(android.app.NotificationManager.class).areNotificationsEnabled())
      h.tile(
          b,
          "Allow notifications",
          () ->
              h.requestPermissions(
                  new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 307));
    h.button(b, "Notifications & precise reminders", 14, h.muted, h::timerSettings).setGravity(17);
  }

  static void timeline(Home h, LinearLayout b, List<Habits.Item> items, boolean today) {
    for (int i = 0; i < items.size(); i++) {
      Habits.Item a = items.get(i);
      boolean first = i == 0, last = i == items.size() - 1;
      boolean checked = today && a.due.toLocalDate().isAfter(LocalDate.now());
      LinearLayout row = h.box(true);
      row.setMinimumHeight(h.dp(78));
      b.addView(row);
      row.addView(
          new View(h) {
            protected void onDraw(Canvas c) {
              float x = getWidth() / 2f, y = getHeight() / 2f;
              Paint p = new Paint(1);
              p.setColor(h.accent);
              p.setStrokeWidth(h.dp(1));
              if (!first) c.drawLine(x, 0, x, y - h.dp(8), p);
              if (!last) c.drawLine(x, y + h.dp(8), x, getHeight(), p);
              p.setStyle(checked ? Paint.Style.FILL : Paint.Style.STROKE);
              p.setStrokeWidth(h.dp(2));
              c.drawCircle(x, y, h.dp(8), p);
              if (checked) {
                p.setColor(h.bg);
                p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(x - h.dp(3), y, x - h.dp(1), y + h.dp(2), p);
                c.drawLine(x - h.dp(1), y + h.dp(2), x + h.dp(4), y - h.dp(3), p);
              }
            }
          },
          h.dp(23),
          -1);
      space(h, row, 10);
      icon(h, row, a.key);
      LinearLayout copy = h.box(false);
      h.flex(row, copy);
      String title =
          Habits.offline(a.key)
              ? "Offline activity"
              : h.visible(a.key) ? h.label(a.key) : "Unavailable";
      text(h, copy, a.name, 18, h.ink, true).setMaxLines(2);
      TextView sub =
          text(h, copy, title.equals(a.name) ? h.sourceHint(a.key) : title, 14, h.muted, false);
      sub.setSingleLine();
      sub.setEllipsize(TextUtils.TruncateAt.END);
      String time =
          checked
              ? "Done"
              : (a.due.toLocalDate().equals(LocalDate.now())
                      ? ""
                      : Habits.date(a.due.toLocalDate()) + "\n")
                  + h.pretty(a.due.toLocalTime());
      TextView when = text(h, row, time, 14, checked ? h.accent : h.ink, false);
      when.setGravity(Gravity.END);
      when.setMaxWidth(h.dp(110));
      row.setFocusable(true);
      row.setOnClickListener(v -> Habits.detail(h, a));
      row.setOnLongClickListener(
          v -> {
            Habits.edit(h, a);
            return true;
          });
    }
  }

  static final ExecutorService icons = Executors.newSingleThreadExecutor();

  static void icon(Home h, LinearLayout row, String k) {
    ImageView icon =
        new ImageView(h) {
          protected void onDraw(Canvas c) {
            if (getDrawable() != null) {
              super.onDraw(c);
              return;
            }
            float x = getWidth() / 2f, y = getHeight() / 2f, r = x * .65f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(h.accent);
            if (Habits.offline(k)) {
              p.setStyle(Paint.Style.STROKE);
              p.setStrokeCap(Paint.Cap.ROUND);
              c.translate(x, y);
              c.scale(r, r);
              p.setStrokeWidth(.12f);
              if (k.equals("offline:book")) {
                Path book = new Path();
                book.moveTo(0, -.55f);
                book.quadTo(.45f, -.82f, .93f, -.68f);
                book.lineTo(.93f, .62f);
                book.quadTo(.5f, .46f, 0, .76f);
                book.close();
                c.drawPath(book, p);
                c.scale(-1, 1);
                c.drawPath(book, p);
              } else if (k.equals("offline:exercise")) {
                c.rotate(-32);
                c.drawLine(-1, 0, 1, 0, p);
                for (int sign : new int[] {-1, 1}) {
                  c.drawLine(sign * .56f, -.6f, sign * .56f, .6f, p);
                  c.drawLine(sign * .82f, -.36f, sign * .82f, .36f, p);
                }
              } else {
                c.drawCircle(0, 0, .83f, p);
                c.drawLine(-.4f, 0, -.1f, .31f, p);
                c.drawLine(-.1f, .31f, .43f, -.32f, p);
              }
            } else if (h.site(k) || k.contains("/@")) {
              p.setStrokeWidth(h.dp(1));
              p.setStyle(Paint.Style.STROKE);
              c.drawCircle(x, y, r, p);
              c.drawOval(x - r * .47f, y - r, x + r * .47f, y + r, p);
              for (int i = -1; i <= 1; i++) {
                float dy = r * i * .43f;
                float dx = (float) Math.sqrt(r * r - dy * dy);
                c.drawLine(x - dx, y + dy, x + dx, y + dy, p);
              }
            } else {
              String label = h.label(k);
              if (!label.isEmpty()) {
                p.setTextSize(h.dp(22));
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(Typeface.DEFAULT_BOLD);
                p.setColor(h.accent);
                c.drawText(
                    label
                        .substring(0, label.offsetByCodePoints(0, 1))
                        .toUpperCase(Locale.getDefault()),
                    x,
                    y - (p.ascent() + p.descent()) / 2,
                    p);
              }
            }
          }
        };
    row.addView(icon, h.dp(40), h.dp(40));
    space(h, row, 12);
    icon.setBackground(h.round(h.surface(), 12));
    icon.setClipToOutline(true);
    if (h.site(k) || Habits.offline(k)) return;
    ShortcutInfo shortcut = h.websites.get(k);
    icon.post(
        () ->
            icons.execute(
                () -> {
                  try {
                    Drawable image =
                        shortcut != null
                            ? h.getSystemService(LauncherApps.class)
                                .getShortcutBadgedIconDrawable(
                                    shortcut, h.getResources().getDisplayMetrics().densityDpi)
                            : h.getPackageManager()
                                .getActivityIcon(ComponentName.unflattenFromString(k));
                    if (image instanceof AdaptiveIconDrawable) {
                      Drawable mono = ((AdaptiveIconDrawable) image).getMonochrome();
                      if (mono == null) return;
                      h.runOnUiThread(
                          () -> {
                            if (!icon.isAttachedToWindow()) return;
                            mono.mutate().setTint(h.accent);
                            icon.clearColorFilter();
                            icon.setPadding(0, 0, 0, 0);
                            icon.setImageDrawable(
                                new AdaptiveIconDrawable(new ColorDrawable(h.surface()), mono));
                          });
                    }
                  } catch (PackageManager.NameNotFoundException | RuntimeException missing) {
                  }
                }));
  }

  static LinearLayout pair(Home h, LinearLayout b) {
    space(h, b, 12);
    LinearLayout row = h.box(true);
    b.addView(row);
    return row;
  }

  static void card(Home h, LinearLayout row, String label, String value, Runnable action) {
    if (row.getChildCount() > 0) space(h, row, 10);
    LinearLayout tile = h.box(false);
    tile.setPadding(h.dp(12), h.dp(11), h.dp(12), h.dp(11));
    tile.setBackground(h.round(h.surface(), 16));
    tile.setFocusable(true);
    tile.setOnClickListener(v -> action.run());
    row.addView(tile, new LinearLayout.LayoutParams(0, -2, 1));
    text(h, tile, label, 14, h.ink, false);
    text(h, tile, value, 20, h.accent, true);
  }
}
