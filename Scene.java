package app.quiethome.launcher;

import android.graphics.*;

final class Scene {
  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path clip = new Path(), shape = new Path(), moon = new Path();
  final Path[] hills = {new Path(), new Path(), new Path()};
  final int accent, bg, ink;
  final Shader warm, cool;
  int minute, rise, set, weather;
  boolean night, morning;

  Scene(int accent, int bg, int ink) {
    this.accent = accent;
    this.bg = bg;
    this.ink = ink;
    warm = glow(accent);
    cool = glow(mix(accent, 0xff90baff, .78f));
    clip.addCircle(0, 0, 122, Path.Direction.CW);
    moon.addCircle(0, 0, 16, Path.Direction.CW);
    Path cut = new Path();
    cut.addCircle(7, -6, 15, Path.Direction.CW);
    moon.op(cut, Path.Op.DIFFERENCE);
    for (int j = 0; j < 3; j++) {
      Path ridge = hills[j];
      ridge.moveTo(-130, 130);
      for (int i = -130; i <= 130; i += 2)
        ridge.lineTo(
            i, 60 + j * 13 + 8 * sin(i * .032f + j * 2.1f + .28f) + 3 * sin(i * .058f + j + 1.57f));
      ridge.lineTo(130, 130);
      ridge.close();
    }
  }

  static float sin(float f) {
    return (float) Math.sin(f);
  }

  static int mix(int a, int b, float t) {
    return Color.rgb(
        (int) (Color.red(a) * (1 - t) + Color.red(b) * t),
        (int) (Color.green(a) * (1 - t) + Color.green(b) * t),
        (int) (Color.blue(a) * (1 - t) + Color.blue(b) * t));
  }

  static Shader glow(int color) {
    return new RadialGradient(
        0,
        0,
        86,
        new int[] {
          0xcc000000 | (color & 0xffffff), 0x48000000 | (color & 0xffffff), color & 0xffffff
        },
        new float[] {0, .48f, 1},
        Shader.TileMode.CLAMP);
  }

  void configure(int m, int sunrise, int sunset, int sky, boolean dark) {
    minute = m;
    rise = sunrise;
    set = sunset;
    weather = sky;
    night = dark;
    morning = !dark && m < 720;
  }

  void tint(int color, int alpha) {
    p.setColor(color);
    p.setAlpha(Math.max(0, Math.min(255, alpha)));
  }

  void draw(Canvas c, long elapsed, float dawn) {
    // All oscillators complete whole cycles. Moving objects wrap outside the clip.
    float phase = Sky.phase(elapsed);
    float angle = (float) (2 * Math.PI * phase);
    c.save();
    c.clipPath(clip);
    p.setStyle(Paint.Style.FILL);
    p.setStrokeCap(Paint.Cap.ROUND);
    boolean wet = weather == 3 || weather == 5;
    int light = night ? mix(accent, 0xffbcd5ff, .82f) : accent;
    if (night) {
      for (int i = 1; i < 41; i++) {
        float x = (i * 73 % 207) - 103, y = (i * 43 % 101) - 99;
        if (Math.abs(x) < 87 && y > -62) continue;
        tint(ink, (int) ((wet ? 36 : 115) * (1 + .62 * sin(angle * (2 + i % 3) + i * 5))));
        c.drawCircle(x, y, i % 6 == 0 ? 1.1f : .65f, p);
      }
    }
    float altitude =
        night ? .62f : Math.max(0, sin(3.14159f * (minute - rise) / Math.max(1, set - rise)));
    float cy = 90 - (36 + 14 * altitude) * dawn + 1.1f * sin(angle * 2);
    c.save();
    c.translate(0, cy);
    float breath = 1 + .06f * sin(angle * 3);
    c.scale(breath, breath);
    p.setShader(night ? cool : warm);
    tint(Color.WHITE, wet ? 95 : night ? 135 : 224);
    c.drawCircle(0, 0, 86, p);
    p.setShader(null);
    tint(light, wet ? 134 : 245);
    if (night) c.drawPath(moon, p);
    else c.drawCircle(0, 0, 17, p);
    c.restore();
    int haze = weather == 0 ? 2 : 6;
    for (int j = 0; j < haze; j++) {
      float x = (j * 83 + 53) % 255 - 127 + (10 + j % 3 * 4) * sin(angle + j * 1.31f);
      float y = weather == 2 ? 42 + j * 7 : 20 + (j * 17) % 33;
      tint(weather == 0 ? light : ink, weather == 0 ? 19 : weather == 2 ? 36 : night ? 25 : 42);
      c.drawRoundRect(x - 45, y, x + 45, y + (weather == 0 ? 1.4f : 4), 4, 4, p);
      if (weather != 0) {
        c.drawOval(x - 25, y - 4, x + 15, y + 3, p);
        c.drawOval(x - 3, y - 2, x + 30, y + 3, p);
      }
    }
    if (morning && !wet && weather != 4) {
      float x = phase * 400 - 134;
      for (int j = 0; j < 5; j++) {
        float bx = x - j * 11, by = 19 + sin(angle * 2 + j * .48f) * 4 + (j % 2) * 7 + j * 2;
        float wing = 2.6f * sin(angle * 29 + j * 1.25f) - 1;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.25f);
        tint(mix(ink, bg, .18f), 200);
        shape.rewind();
        shape.moveTo(bx - 4, by + wing);
        shape.quadTo(bx - 1, by - 1, bx, by + 1);
        shape.quadTo(bx + 2, by - 1, bx + 4, by + wing);
        c.drawPath(shape, p);
      }
    }
    p.setStyle(Paint.Style.FILL);
    for (int j = 0; j < 3; j++) {
      p.setColor(mix(light, bg, j == 0 ? .54f : j == 1 ? .74f : .92f));
      c.drawPath(hills[j], p);
      if (weather == 2 && j < 2) {
        tint(ink, 28);
        float drift = sin(angle + j) * 30;
        c.drawOval(-105 + drift, 65 + j * 13, 94 + drift, 72 + j * 13, p);
      }
    }
    if (wet || weather == 4) {
      boolean snow = weather == 4;
      for (int i = 1; i <= (weather == 5 ? 88 : 56); i++) {
        float y = (i * 61 + phase * 264 * (snow ? 1 + i % 2 : 7 + i % 6)) % 264 - 132;
        float x = (i * 97 % 251) - 125 + (snow ? sin(angle * 3 + i) * 5 : -y * .22f);
        float alpha = Sky.fade(118 - Math.abs(y), 25);
        float clockMask =
            Sky.fade(94 - Math.abs(x), 14) * Sky.fade(y + 72, 16) * Sky.fade(17 - y, 14);
        alpha *= 1 - .88f * clockMask;
        tint(night ? 0xffbadbff : ink, (int) (alpha * (snow ? 166 : night ? 128 : 93)));
        if (snow) c.drawCircle(x, y, .7f + i % 3 * .37f, p);
        else {
          p.setStrokeWidth(.7f + i % 2 * .32f);
          c.drawLine(x, y, x - 1.6f, y + 7, p);
        }
      }
    }
    c.restore();
  }
}
