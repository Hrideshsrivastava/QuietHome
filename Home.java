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
  boolean drawer, held, live;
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

  void paintTheme() {
    boolean light =
        get("theme").equals("Paper")
            || (get("theme").equals("System")
                && (getResources().getConfiguration().uiMode & 48) == 16);
    bg = light ? 0xfff8f5ec : get("theme").equals("Black") ? Color.BLACK : 0xff121414;
    ink = light ? 0xff20231f : 0xfff6f2e9;
    accent = light ? 0xff994021 : 0xffffae80;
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
    setContentView(root);
    getOnBackInvokedDispatcher()
        .registerOnBackInvokedCallback(
            0,
            () -> {
              if (drawer) show(false);
            });
    held = isHome();
    show(false);
    IntentFilter changes = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
    changes.addAction(Intent.ACTION_PACKAGE_REMOVED);
    changes.addAction(Intent.ACTION_PACKAGE_CHANGED);
    changes.addDataScheme("package");
    registerReceiver(events, changes, RECEIVER_NOT_EXPORTED);
    IntentFilter dates = new IntentFilter(Intent.ACTION_DATE_CHANGED);
    dates.addAction(Intent.ACTION_TIMEZONE_CHANGED);
    dates.addAction(Intent.ACTION_TIME_CHANGED);
    registerReceiver(events, dates, RECEIVER_NOT_EXPORTED);
  }

  final BroadcastReceiver events =
      new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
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
    close();
    show(false);
  }

  protected void onPause() {
    live = false;
    if (gate != null) gate.dismiss();
    super.onPause();
  }

  protected void onResume() {
    super.onResume();
    Updates.schedule(this);
    live = true;
    held = isHome();
    if (!held && on("active")) put("active", "");
    if (held && !on("seen")) {
      put("seen", "1");
      put("active", "1");
    }
    refresh();
  }

  void refresh() {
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
                found.put(k, r.loadLabel(pm).toString());
                if (a.packageName.contains("permissioncontroller")
                    || a.packageName.contains("deskclock")) protect.add(a.packageName);
              }
              runOnUiThread(
                  () -> {
                    if (id != generation || isDestroyed()) return;
                    safe = protect;
                    boolean changed = !apps.equals(found);
                    apps = found;
                    if (!live) return;
                    if (!drawer && (dialog == null || !dialog.isShowing())) show(false);
                    else if (drawer && changed) filter();
                  });
            })
        .start();
  }

  public boolean dispatchTouchEvent(MotionEvent e) {
    if (e.getAction() == 0) {
      x = e.getX();
      y = e.getY();
    }
    if (e.getAction() == 1) {
      float dx = e.getX() - x, dy = e.getY() - y;
      boolean side =
          Math.abs(dx) > dp(70) && Math.abs(dx) > 2 * Math.abs(dy) && (drawer ? dx > 0 : dx < 0);
      String key = dy < 0 ? "Up" : "Down";
      boolean vert =
          !drawer
              && Math.abs(dy) > dp(85)
              && Math.abs(dy) > 2 * Math.abs(dx)
              && !get(key).isEmpty()
              && !scroll.canScrollVertically(dy < 0 ? 1 : -1);
      if (side || vert) {
        e.setAction(3);
        super.dispatchTouchEvent(e);
        if (side) show(!drawer);
        else shortcut(key);
        return true;
      }
    }
    return super.dispatchTouchEvent(e);
  }

  ScrollView scroll;
  EditText search;
  ListView list;

  void show(boolean all) {
    boolean change = drawer != all;
    drawer = all;
    query = "";
    if (!all)
      getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
    root.removeAllViews();
    paintTheme();
    body = box(false);
    flex(root, body);
    if (change && !on("still") && android.animation.ValueAnimator.areAnimatorsEnabled()) {
      body.setTranslationX(dp(all ? 44 : -44));
      body.setAlpha(.15f);
      body.animate()
          .translationX(0)
          .alpha(1)
          .setDuration(285)
          .setInterpolator(new android.view.animation.PathInterpolator(.2f, .8f, .2f, 1))
          .start();
    }
    if (all) {
      catalog();
      return;
    }
    scroll = new ScrollView(this);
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
    if (!on("noClock")) clock(page, true);
    if (!on("noDate")) clock(page, false);
    if (!on("plain") && !on("noClock")) page.addView(new Horizon(), -1, dp(92));
    if (get("day").equals(LocalDate.now().toString()) && !get("today").isEmpty())
      button(page, get("today"), 17, accent, this::today);
    flex(page, new View(this));
    for (String k : pins()) if (visible(k)) entry(page, k, true);
    page.addView(new View(this), -1, dp(24));
    LinearLayout bar = box(true);
    body.addView(bar);
    for (String key : new String[] {"Left", "Apps", "Right"}) {
      if (key.equals("Apps")) button(bar, "All apps  ↗", 15, accent, () -> show(true));
      else if (valid(key)) button(bar, label(get(key)), 14, muted, () -> shortcut(key));
      else flex(bar, new View(this));
    }
  }

  class Horizon extends View {
    Paint pen = new Paint(3);
    Path path = new Path();
    float phase;

    Horizon() {
      super(Home.this);
      if (!on("still") && android.animation.ValueAnimator.areAnimatorsEnabled()) {
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0, 1);
        a.setDuration(1200);
        a.addUpdateListener(
            v -> {
              phase = v.getAnimatedFraction();
              invalidate();
            });
        a.start();
      } else phase = 1;
    }

    protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight(), cx = w * (align == 5 ? .26f : .74f);
      pen.setStyle(Paint.Style.FILL);
      pen.setColor(accent);
      c.drawCircle(cx, h * (.55f - .21f * phase), h * .21f, pen);
      pen.setStrokeWidth(dp(1));
      pen.setStyle(Paint.Style.STROKE);
      for (int j = 0; j < 12; j++) {
        path.reset();
        pen.setAlpha(200 - j * 14);
        for (int i = 0; i <= 100; i++) {
          float u = i * .01f,
              v =
                  h
                      * (.55f
                          + j * .033f
                          + .092f * (float) Math.sin(u * 6 + j * .17 + phase)
                          + .05f * (float) Math.sin(u * 11 - phase));
          if (i == 0) path.moveTo(0, v);
          else path.lineTo(u * w, v);
        }
        c.drawPath(path, pen);
      }
    }
  }

  void clock(LinearLayout page, boolean time) {
    TextClock t = new TextClock(this);
    style(t, "", time ? 68 : 19, time ? ink : muted);
    t.setTypeface(Typeface.create("sans-serif-light", 0));
    t.setLetterSpacing(time ? -.055f : 0);
    t.setFormat12Hour(time ? "h:mm a" : "EEEE, MMMM d");
    t.setFormat24Hour(time ? "HH:mm" : "EEEE, MMMM d");
    t.setAutoSizeTextTypeUniformWithConfiguration(14, time ? 72 : 19, 1, 2);
    t.setSingleLine();
    t.setFocusable(true);
    t.setOnClickListener(
        v ->
            start(
                time
                    ? new Intent(AlarmClock.ACTION_SHOW_ALARMS)
                    : new Intent(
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

  String label(String k) {
    return k.equals("Search")
        ? k
        : get("alias" + k).isEmpty() ? apps.getOrDefault(k, "Unavailable") : get("alias" + k);
  }

  boolean valid(String key) {
    return visible(get(key)) || get(key).equals("Search");
  }

  void shortcut(String key) {
    if (!valid(key)) return;
    if (get(key).equals("Search")) {
      show(true);
      focus();
    } else open(get(key));
  }

  void focus() {
    search.requestFocus();
    search.postDelayed(
        () -> {
          if (drawer) getSystemService(InputMethodManager.class).showSoftInput(search, 1);
        },
        160);
  }

  ArrayList<String> results = new ArrayList<>();

  void catalog() {
    LinearLayout nav = box(true);
    body.addView(nav);
    button(nav, "← Home", 15, accent, () -> show(false));
    button(nav, "Help", 15, muted, this::help);
    button(nav, "Settings", 15, ink, this::settings);
    body.setFocusableInTouchMode(true);
    body.requestFocus();
    search = new EditText(this);
    search.setSingleLine();
    search.setHint("Search apps");
    search.setTextColor(ink);
    search.setHintTextColor(muted);
    search.setMinHeight(dp(56));
    search.setBackgroundTintList(android.content.res.ColorStateList.valueOf(accent));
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
            LinearLayout row = recycled == null ? box(true) : (LinearLayout) recycled;
            bind(row, results.get(n), false);
            return row;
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
    style(empty, "No matching apps", 16, muted);
    body.addView(empty);
    list.setEmptyView(empty);
    if (on("keyboard")) focus();
    filter();
  }

  int rank(String s) {
    s = s.toLowerCase();
    return s.equals(query) ? 0 : s.startsWith(query) ? 1 : s.contains(query) ? 2 : 3;
  }

  Set<String> duplicates = new HashSet<>();

  void filter() {
    results.clear();
    duplicates.clear();
    Set<String> names = new HashSet<>();
    Map<String, Integer> ranks = new HashMap<>();
    for (String k : apps.keySet())
      if (visible(k)) {
        if (!names.add(label(k))) duplicates.add(label(k));
        int r = Math.min(rank(label(k)), rank(apps.get(k)));
        if (r < 3) {
          results.add(k);
          ranks.put(k, r);
        }
      }
    Collator coll = Collator.getInstance();
    results.sort(
        Comparator.comparingInt((String k) -> ranks.get(k)).thenComparing(this::label, coll));
    for (String k : items("folders")) if (rank(label(k)) < 3) results.add(0, k);
    ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
    list.setSelection(0);
  }

  void entry(LinearLayout b, String k, boolean pin) {
    LinearLayout row = box(true);
    b.addView(row);
    bind(row, k, pin);
  }

  void bind(LinearLayout row, String k, boolean pin) {
    if (row.getChildCount() == 0) {
      button(row, "", size, ink, () -> {});
      TextView more = new TextView(this);
      style(more, "•••", 13, muted);
      more.setGravity(17);
      row.addView(more, dp(48), -2);
    }
    TextView t = (TextView) row.getChildAt(0), m = (TextView) row.getChildAt(1);
    t.setText(
        (folder(k) ? "◇  " : "") + label(k) + (duplicates.contains(label(k)) ? "\n" + k : ""));
    t.setTextSize(pin ? size + 6 : size);
    t.setTextColor(folder(k) ? accent : ink);
    t.setOnClickListener(v -> open(k));
    t.setOnLongClickListener(
        v -> {
          actions(k);
          return true;
        });
    m.setContentDescription("Actions for " + label(k));
    m.setFocusable(true);
    m.setOnClickListener(v -> actions(k));
    if (pin) {
      m.setOnLongClickListener(
          v -> v.startDragAndDrop(null, new View.DragShadowBuilder(row), k, View.DRAG_FLAG_OPAQUE));
      row.setOnDragListener(
          (v, e) -> {
            if (!(e.getLocalState() instanceof String)) return false;
            if (e.getAction() == DragEvent.ACTION_DRAG_ENTERED) v.setAlpha(.48f);
            if (e.getAction() == DragEvent.ACTION_DRAG_EXITED
                || e.getAction() == DragEvent.ACTION_DRAG_ENDED) v.setAlpha(1);
            if (e.getAction() == DragEvent.ACTION_DROP)
              move((String) e.getLocalState(), pins().indexOf(k));
            return true;
          });
    }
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

  void choose(String title, List<String> values, Consumer<Integer> act) {
    dialog =
        builder(title)
            .setItems(values.toArray(new String[0]), (d, i) -> act.accept(i))
            .setNegativeButton("Cancel", null)
            .show();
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
    ask(
        title + "  ·  1–" + max,
        "" + def,
        4,
        s -> {
          try {
            int n = Integer.parseInt(s);
            if (n >= 1 && n <= max) {
              ok.accept(n);
              return;
            }
          } catch (Exception ignored) {
          }
          toast("Enter a whole number from 1 to " + max);
        });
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
          if (i < 0) a.add(k);
          else a.remove(k);
          save("pins", a);
          show(drawer);
        });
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
                  if (!s.isEmpty()) put("alias" + k, s);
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
            put("alias" + k, "");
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
                    a.remove(k);
                    save("pins", a);
                    show(drawer);
                  }));
      Uri uri = Uri.fromParts("package", pkg(k), null);
      o.add("App info", () -> start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)));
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
    o.add("Weekly schedule", () -> schedule(id));
    o.add("Test a 3-second pause", this::demo);
    o.showMenu(label(k) + (allowed(k) ? " · Launcher only" : " · Inactive"));
  }

  void schedule(String id) {
    Options o = new Options();
    for (String s : items("weekly" + id))
      o.add(
          s,
          () ->
              menu(
                  "Delete this schedule?",
                  "Delete",
                  () -> {
                    ArrayList<String> a = items("weekly" + id);
                    a.remove(s);
                    save("weekly" + id, a);
                    schedule(id);
                  }));
    o.add(
        "Add hours",
        () ->
            ask(
                "Days (Mon = 1) and 24-hour times",
                "12345 22:00 07:00",
                19,
                s -> {
                  if (!s.matches(
                          "[1-7]{1,7} ([01][0-9]|2[0-3]):[0-5][0-9] ([01][0-9]|2[0-3]):[0-5][0-9]")
                      || s.split(" ")[1].equals(s.split(" ")[2])) {
                    toast("Use days and two different times");
                    return;
                  }
                  ArrayList<String> a = items("weekly" + id);
                  a.add(s);
                  save("weekly" + id, a);
                  schedule(id);
                }));
    o.add(
        "Suspend schedules  ·  " + state("skip" + id),
        () -> {
          flip("skip" + id);
          schedule(id);
        });
    o.showMenu("Weekly blocks");
  }

  void open(String k) {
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

  void attempt(String k, int step) {
    if (!live) return;
    if (!apps.containsKey(k)) {
      toast("App unavailable");
      return;
    }
    String id = pkg(k);
    if (allowed(k)) {
      String reason = left("block" + id) > 0 ? "Manual block · " + remaining("block" + id) : "";
      if (!on("skip" + id))
        for (String s : items("weekly" + id))
          if (Schedule.inside(s, LocalDateTime.now())) reason += "\nWeekly · " + s;
      if (!reason.isEmpty()) {
        Options o = new Options();
        o.add("Home", () -> show(false));
        o.add("Settings", this::settings);
        o.showMenu(label(k) + "\n" + reason);
        return;
      }
      if (step == 0 && number("delay" + id) > 0) {
        countdown(label(k), (int) number("delay" + id), () -> attempt(k, 1));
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
    start(
        Intent.makeMainActivity(ComponentName.unflattenFromString(k))
            .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
  }

  void countdown(String name, int seconds, Runnable done) {
    long end = now() + seconds * 1000L;
    ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    progress.setMax(seconds * 1000);
    progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
    AlertDialog d =
        builder(name)
            .setMessage("Take a breath")
            .setView(progress)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Continue", null)
            .show();
    dialog = gate = d;
    Button next = d.getButton(-1);
    next.setEnabled(false);
    next.setOnClickListener(
        v -> {
          if (live && now() >= end) {
            d.dismiss();
            done.run();
          }
        });
    progress.post(
        new Runnable() {
          long previous = -1;

          public void run() {
            if (!d.isShowing()) return;
            long left = Math.max(0, end - now()), value = (left + 999) / 1000;
            progress.setProgress(seconds * 1000 - (int) left, true);
            if (previous != value)
              d.setMessage(value == 0 ? "Ready when you are" : value + " s remaining");
            previous = value;
            if (left == 0) next.setEnabled(true);
            else progress.postDelayed(this, 80);
          }
        });
  }

  void demo() {
    countdown(
        "Practice  ·  Mock Messages",
        3,
        () -> menu("Practice  ·  2 simulated alerts. No app was opened.", "Finish", () -> {}));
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
    o.showMenu("Quiet Home " + Updates.version(this) + "\n" + get("updateStatus"));
  }

  void settings() {
    Options o = new Options();
    o.add(held ? "Default Home  ·  Change" : "Preview  ·  Make default", this::chooser);
    o.add("Appearance", () -> appearance(new HashMap<>()));
    o.add("Shortcuts & swipes", this::shortcuts);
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
                          show(true);
                        });
                    a.showMenu(label(k));
                  });
          h.showMenu("Hidden here only · visible in Android");
        });
    o.add("Today priority", this::today);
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
                  settings();
                });
          for (String k : apps.keySet()) if (visible(k)) r.add(label(k), () -> rules(k));
          r.showMenu(
              "Only opens from Quiet Home are checked. Notifications, Recents and links bypass"
                  + " rules.");
        });
    o.add(
        "Pause all interventions  ·  " + remaining("pause"),
        () ->
            choose(
                "Pause all",
                Arrays.asList("15 minutes", "One hour", "Until resumed", "Resume now"),
                i -> {
                  if (i == 2) put("pause", "" + Long.MAX_VALUE);
                  else until("pause", new int[] {15, 60, 0, 0}[i]);
                  settings();
                }));
    o.add(
        "Device-wide color correction",
        () -> start(new Intent("android.settings.COLOR_CORRECTION_SETTINGS")));
    o.add("App updates · " + state("autoUpdate"), this::updates);
    o.add("Help & practice", this::help);
    o.add("Reset options", this::reset);
    o.showMenu("Quiet Home");
  }

  void shortcuts() {
    Options o = new Options();
    for (String k : new String[] {"Left", "Right", "Up", "Down"}) {
      o.add(
          k + "  ·  " + (valid(k) ? label(get(k)) : "None"),
          () -> {
            Options r = new Options();
            r.add("None", () -> put(k, ""));
            r.add("Search", () -> put(k, "Search"));
            for (String a : apps.keySet()) if (visible(a)) r.add(label(a), () -> put(k, a));
            r.showMenu(k);
          });
      if (valid(k)) o.add("Open " + label(get(k)), () -> shortcut(k));
    }
    o.showMenu("Bottom buttons & swipes");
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
                  if (i == 0) for (String k : appearanceKeys) put(k, "");
                  if (i == 1) put("today", "");
                  if (i == 2)
                    for (String k : p.getAll().keySet())
                      if (k.matches(
                          "(boot|elapsed)?(weekly|skip|block|delay|intent|pause|essential).*"))
                        put(k, "");
                  if (i == 3) {
                    p.edit().clear().apply();
                    Updates.schedule(this);
                  }
                  show(false);
                }));
  }

  void help() {
    Options o = new Options();
    o.add("Try a demo", this::demo);
    o.add(
        "Home and favorites",
        () ->
            menu(
                "Swipe left for apps. Tap ••• to pin. Hold and drag the dots on Home to reorder, or"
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
                "Choose Quiet Home as default, then hold an app and select Launch rules. Only"
                    + " launches from here are checked. Pause all in Settings.",
                "Done",
                () -> {}));
    o.add("Recovery", this::chooser);
    o.add("Skip", () -> {});
    o.showMenu("Offline help");
  }
}
