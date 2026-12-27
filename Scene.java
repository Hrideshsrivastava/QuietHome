package app.quiethome.launcher;

import android.graphics.*;

final class Scene {
  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path clip = new Path(), shape = new Path(), moon = new Path();
  final Path[] hills = {new Path(), new Path(), new Path()};
  final int accent, bg, ink;
  final Shader warm, cool;
  final Path cloud = new Path(), veil = new Path(), wisp = new Path();
  final Shader[] cloudFill = new Shader[2], mist = new Shader[2];
  final Shader[][] slopes = new Shader[2][3];
  int minute, rise, set, weather;
  boolean night, morning;

  Scene(int accent, int bg, int ink) {
    this.accent = accent;
    this.bg = bg;
    this.ink = ink;
    warm = glow(accent);
    cool = glow(mix(accent, 0xff90baff, .78f));
    // One continuous contour per bank keeps the backlight off internal seams.
    cloud.moveTo(-62, 0);
    cloud.cubicTo(-55, -2, -52, -6, -43, -5);
    cloud.cubicTo(-40, -11, -34, -14, -28, -12);
    cloud.cubicTo(-25, -19, -21, -19, -17, -19);
    cloud.cubicTo(-12, -31, 5, -30, 10, -19);
    cloud.cubicTo(17, -22, 23, -15, 24, -10);
    cloud.cubicTo(32, -13, 38, -9, 41, -5);
    cloud.cubicTo(52, -5, 53, -1, 62, 0);
    cloud.cubicTo(30, 3, -36, 2, -62, 0);
    cloud.close();
    veil.moveTo(-62, 0);
    veil.cubicTo(-46, -1, -43, -9, -29, -7);
    veil.cubicTo(-17, -17, -11, -9, -2, -10);
    veil.cubicTo(5, -11, 7, -19, 21, -15);
    veil.cubicTo(31, -11, 28, -6, 38, -6);
    veil.cubicTo(48, -6, 49, -2, 62, 0);
    veil.cubicTo(38, 2, -21, 4, -62, 0);
    veil.close();
    wisp.moveTo(-70, 0);
    wisp.cubicTo(-30, 0, -16, -9, 12, -5);
    wisp.cubicTo(33, -3, 46, -3, 70, -4);
    wisp.cubicTo(14, 1, -25, 2, -70, 0);
    wisp.close();
    for (int i = 0; i < 2; i++) {
      int sun = i == 0 ? accent : mix(accent, 0xffbcd5ff, .82f);
      int edge = mix(sun, ink, .45f);
      cloudFill[i] =
          new LinearGradient(
              0,
              -26,
              0,
              2,
              new int[] {edge, mix(sun, bg, .45f), mix(sun, bg, .86f)},
              new float[] {0, .56f, 1},
              Shader.TileMode.CLAMP);
      int vapor = edge & 0xffffff;
      mist[i] =
          new LinearGradient(
              0,
              -16,
              0,
              14,
              new int[] {vapor, 0x89000000 | vapor, vapor},
              null,
              Shader.TileMode.CLAMP);
      for (int j = 0; j < 3; j++) {
        int top = mix(sun, bg, .45f + .19f * j);
        slopes[i][j] =
            new LinearGradient(
                0, 50 + 13 * j, 0, 111 + j * 6, top, mix(top, bg, .76f), Shader.TileMode.CLAMP);
      }
    }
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

  void fog(Canvas c, float angle, int layer) {
    c.save();
    c.translate(24 * sin(angle + layer * 1.7f), 37 + layer * 13 + sin(angle * 2 + layer) * 2);
    c.rotate(layer % 2 == 0 ? -3 : 3);
    p.setShader(mist[night ? 1 : 0]);
    tint(Color.WHITE, layer == 0 ? 80 : 155);
    c.drawRect(-170, -16, 170, 14, p);
    p.setShader(null);
    c.restore();
  }

  void atmosphere(Canvas c, float phase, float angle, int light) {
    if (weather == 2) {
      fog(c, angle, 0);
      fog(c, angle, 1);
      return;
    }
    int side = night ? 1 : 0;
    if (weather == 0) {
      for (int i = 0; i < 3; i++) {
        c.save();
        c.translate(i * 84 - 90 + 18 * sin(angle + i), 28 + i * 10);
        c.scale(.75f, .55f);
        tint(light, night ? 14 : 32);
        c.drawPath(wisp, p);
        c.restore();
      }
      return;
    }
    // Wrap each layer as a repeating strip. The second copy enters before the first leaves.
    float pulse = weather == 5 ? Sky.fade(sin(angle * 2 - .7f) - .83f, .17f) : 0;
    for (int layer = 0; layer < 2; layer++) {
      float speed = layer == 0 ? 0 : 1;
      float spacing = layer == 0 ? 145 : 128;
      for (int i = 0; i < 3; i++) {
        float center = ((phase * speed * 3 + i + .55f + layer * .29f) % 3 - 1.5f) * spacing;
        for (int tile = -1; tile <= 1; tile++) {
          float x = center + tile * 3 * spacing + (layer == 0 ? 15 * sin(angle + i) : 0);
          if (Math.abs(x) > 235) continue;
          float y = (layer == 0 ? 31 : 52) + sin(angle * 2 + i * 2.1f) * 1.6f + i * 3;
          float sx = (layer == 0 ? .69f : .89f) + i * .105f;
          float sy = (layer == 0 ? .47f : .86f) + .075f * sin(angle * 2 + i) + i * .055f;
          if (weather == 5) sy *= 1.25f;
          c.save();
          c.translate(x, y);
          c.scale(i == 1 ? -sx : sx, sy);
          Path bank = (i + layer) % 3 == 0 ? veil : cloud;
          float lit = 1 - Math.min(1, Math.abs(x) / 150);
          float opacity = (.27f + .73f * Sky.fade(Math.abs(x), 80)) * (weather == 4 ? .75f : 1);
          if (weather == 5) opacity = .5f + .5f * opacity;
          c.save();
          c.translate(0, -.82f);
          tint(
              mix(ink, light, .5f),
              (int) ((48 + lit * 95 + 45 * pulse) * (night ? .72f : 1) * opacity));
          c.drawPath(bank, p);
          c.restore();
          p.setShader(cloudFill[side]);
          tint(Color.WHITE, (int) ((layer == 0 ? 115 : 202) * (night ? .79f : 1) * opacity));
          c.drawPath(bank, p);
          p.setShader(null);
          c.translate(-7 + 4 * sin(angle + i), 1);
          c.scale(.85f, .62f);
          tint(mix(bg, light, .14f), (int) (opacity * (layer == 1 ? 86 : 42)));
          c.drawPath(veil, p);
          c.translate(26, 5);
          tint(light, (int) (opacity * (layer == 1 ? 42 : 19)));
          c.drawPath(wisp, p);
          c.restore();
        }
      }
    }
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
    if (night && weather == 0) {
      float t = (phase - .22f) / .075f;
      if (t > 0 && t < 1) {
        float x = 68 - 104 * t, y = -101 + 34 * t;
        for (int i = 0; i < 12; i++) {
          tint(light, (int) (180 * sin(t * 3.14159f) * (1 - i / 12f)));
          p.setStrokeWidth(1.15f - i * .075f);
          c.drawLine(x + i * 2, y - i * .65f, x + i * 2 + 2, y - i * .65f - .65f, p);
        }
      }
    }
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
    atmosphere(c, phase, angle, light);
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
      p.setColor(Color.WHITE);
      p.setShader(slopes[night ? 1 : 0][j]);
      c.drawPath(hills[j], p);
      p.setShader(null);
      if (weather == 2 && j < 2) {
        fog(c, angle, j + 2);
      }
    }
    if (wet) {
      for (int i = 0; i < 9; i++) {
        float t = (phase * (6 + i % 3) + i * .37f) % 1;
        float x = (i * 71 % 151) - 75, y = 78 + i * 13 % 25;
        tint(light, (int) (80 * sin(t * 3.14159f) * (1 - t)));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(.55f);
        c.drawOval(x - 6 * t, y - 1.4f * t, x + 6 * t, y + 1.4f * t, p);
      }
      p.setStyle(Paint.Style.FILL);
    }
    if (wet || weather == 4) {
      boolean snow = weather == 4;
      for (int i = 1; i <= (weather == 5 ? 88 : 56); i++) {
        float y =
            ((i * 61 + (i * i * 37 % 223)) + phase * 264 * (snow ? 1 + i % 2 : 7 + i % 6)) % 264
                - 132;
        float x =
            (i * 97 % 251)
                - 125
                + (snow
                    ? sin(angle * (2 + i % 3) + i) * (4 + i % 7)
                    : -y * .22f + 3 * sin(angle * 2 + i));
        float alpha = Sky.fade(118 - Math.abs(y), 25);
        float clockMask =
            Sky.fade(94 - Math.abs(x), 14) * Sky.fade(y + 72, 16) * Sky.fade(17 - y, 14);
        alpha *= 1 - .88f * clockMask;
        tint(night ? 0xffbadbff : ink, (int) (alpha * (snow ? 166 : night ? 128 : 93)));
        if (snow) c.drawCircle(x, y, .7f + i % 3 * .37f, p);
        else {
          p.setStrokeWidth(.7f + i % 2 * .32f);
          float len = 4 + i % 5;
          c.drawLine(x, y, x - len * .22f, y + len, p);
        }
      }
    }
    c.restore();
  }
}
