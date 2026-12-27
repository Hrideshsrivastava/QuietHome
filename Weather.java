package app.quiethome.launcher;

import java.io.*;
import java.net.*;
import java.time.*;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class Weather {
  final Home h;

  Weather(Home home) {
    h = home;
  }

  int generation;
  boolean busy;

  static JSONObject read(String url) throws Exception {
    HttpsURLConnection conn = (HttpsURLConnection) new URL(url).openConnection();
    conn.setConnectTimeout(9000);
    conn.setReadTimeout(10000);
    conn.setInstanceFollowRedirects(false);
    try (InputStream stream = conn.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[4096];
      int n;
      while ((n = stream.read(buffer)) != -1) {
        if (out.size() + n > 65536) throw new IOException();
        out.write(buffer, 0, n);
      }
      return new JSONObject(out.toString("UTF-8"));
    } finally {
      conn.disconnect();
    }
  }

  void search(String city) {
    if (city.length() < 2) {
      h.toast("Enter a city name");
      return;
    }
    int id = ++generation;
    busy = false;
    h.toast("Finding cities…");
    new Thread(
            () -> {
              List<String> places = new ArrayList<>(), coords = new ArrayList<>();
              try {
                JSONArray results =
                    read("https://geocoding-api.open-meteo.com/v1/search?count=8&language=en&format=json&name="
                            + URLEncoder.encode(city, "UTF-8"))
                        .optJSONArray("results");
                if (results != null)
                  for (int j = 0; j < results.length(); j++) {
                    JSONObject r = results.getJSONObject(j);
                    double lat = r.getDouble("latitude"), lon = r.getDouble("longitude");
                    if (Math.abs(lat) > 90 || Math.abs(lon) > 180) continue;
                    String region = r.optString("admin1", "");
                    places.add(
                        r.getString("name")
                            + (region.isEmpty() ? "" : ", " + region)
                            + ", "
                            + r.optString("country", ""));
                    coords.add(String.format(Locale.ROOT, "%.2f,%.2f", lat, lon));
                  }
              } catch (Exception ignored) {
              }
              h.runOnUiThread(
                  () -> {
                    if (id != generation
                        || !h.live
                        || h.isDestroyed()
                        || (h.dialog != null && h.dialog.isShowing())) return;
                    if (places.isEmpty()) {
                      h.toast("No cities found. Check spelling or connection.");
                      return;
                    }
                    h.choose(
                        "Weather for",
                        places,
                        n -> {
                          clear();
                          h.put("place", places.get(n));
                          h.put("coords", coords.get(n));
                          h.show(false);
                          refresh(true);
                        });
                  });
            })
        .start();
  }

  void clear() {
    generation++;
    busy = false;
    for (String key :
        new String[] {
          "place",
          "coords",
          "forecast",
          "fetched",
          "attempted",
          "rise",
          "set",
          "zone",
          "skyManual",
          "polar"
        }) h.put(key, "");
  }

  void refresh(boolean manual) {
    String city = h.get("coords");
    if (busy
        || city.isEmpty()
        || (!manual
            && (!h.live
                || h.drawer
                || ((h.on("plain") || h.on("noClock")) && !h.on("weatherHue"))
                || !Sky.due(System.currentTimeMillis(), h.number("attempted"))))) return;
    String[] xy = city.split(",");
    if (xy.length != 2) return;
    busy = true;
    int id = ++generation;
    h.put("attempted", "" + System.currentTimeMillis());
    new Thread(
            () -> {
              try {
                JSONObject data =
                    read(
                        "https://api.open-meteo.com/v1/forecast?latitude="
                            + xy[0]
                            + "&longitude="
                            + xy[1]
                            + "&current=weather_code,is_day&daily=sunrise,sunset&timezone=auto&forecast_days=1");
                JSONObject current = data.getJSONObject("current"),
                    daily = data.getJSONObject("daily");
                int sky = Sky.condition(current.getInt("weather_code"));
                String zone = ZoneId.of(data.getString("timezone")).getId();
                String sunrise = daily.getJSONArray("sunrise").optString(0, ""),
                    sunset = daily.getJSONArray("sunset").optString(0, "");
                String polar = current.getInt("is_day") == 1 ? "day" : "night";
                h.runOnUiThread(
                    () -> {
                      if (!valid(id, city)) return;
                      busy = false;
                      h.p
                          .edit()
                          .putString("forecast", "" + sky)
                          .putString("zone", zone)
                          .putString("rise", sunrise)
                          .putString("set", sunset)
                          .putString("polar", polar)
                          .putString("fetched", "" + System.currentTimeMillis())
                          .apply();
                      h.refreshAccent();
                      if (h.dial != null) h.dial.sync();
                      if (manual && h.live) h.toast(Sky.NAMES[sky] + " · " + h.get("place"));
                    });
              } catch (Exception ignored) {
                h.runOnUiThread(
                    () -> {
                      if (valid(id, city)) {
                        busy = false;
                        if (manual && h.live)
                          h.toast("Weather unavailable. Check your connection.");
                      }
                    });
              }
            })
        .start();
  }

  boolean valid(int id, String city) {
    return !h.isDestroyed() && generation == id && city.equals(h.get("coords"));
  }

  int condition() {
    if (h.get("coords").isEmpty()) return (int) h.number("skyManual");
    return Sky.fresh(System.currentTimeMillis(), h.number("fetched"))
        ? (int) h.number("forecast")
        : 0;
  }

  final class Light {
    int rise = 360, set = 1080, minute = Sky.minutes(LocalTime.now()), sky = condition();
    boolean night = !Sky.daylight(minute, rise, set);

    Light() {
      if (!h.get("coords").isEmpty()
          && Sky.fresh(System.currentTimeMillis(), h.number("fetched"))) {
        try {
          minute = Sky.minutes(LocalTime.now(ZoneId.of(h.get("zone"))));
          rise = Sky.minutes(LocalDateTime.parse(h.get("rise")).toLocalTime());
          set = Sky.minutes(LocalDateTime.parse(h.get("set")).toLocalTime());
          night = !Sky.daylight(minute, rise, set);
        } catch (DateTimeException e) {
          night = h.get("polar").equals("night");
        }
      }
    }

    int color() {
      return Sky.accent(sky, minute, rise, set, night, h.bg == 0xfff8f5ec);
    }
  }

  void settings() {
    Home.Options o = h.new Options();
    o.add("Weather accent  ·  " + h.state("weatherHue"), h::palette);
    if (!h.get("coords").isEmpty()) {
      String status =
          Sky.fresh(System.currentTimeMillis(), h.number("fetched"))
              ? Sky.NAMES[condition()]
                  + " · "
                  + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
                      .format(new Date(h.number("fetched")))
              : "Awaiting current conditions";
      o.add(h.get("place") + "\n" + status + "  ·  Refresh", () -> refresh(true));
      o.add(
          "Turn off live weather & forget city",
          () -> {
            clear();
            h.show(false);
          });
    }
    o.add(
        h.get("coords").isEmpty() ? "Use live weather" : "Change city",
        () ->
            h.menu(
                "Open-Meteo receives your city search, approximate city coordinates and IP address."
                    + " No GPS or app history is sent. Updates about every 30 minutes on Home.",
                "Choose city",
                () -> h.ask("City name", "", 70, this::search)));
    o.add(
        "Offline sky  ·  " + Sky.NAMES[(int) h.number("skyManual")],
        () ->
            h.choose(
                "Offline • forget city and use phone time",
                Arrays.asList(Sky.NAMES),
                n -> {
                  clear();
                  h.put("skyManual", "" + n);
                  h.show(false);
                }));
    o.add(
        "Preview scenes",
        () ->
            h.choose(
                "Preview for 20 seconds",
                Arrays.asList(
                    "Morning birds",
                    "Afternoon rain",
                    "Moonlit rain",
                    "Night sky",
                    "Evening snow",
                    "Morning mist",
                    "Thunderclouds",
                    "Sunlit clouds",
                    "Moonlit clouds",
                    "Sunset"),
                i -> {
                  h.show(false);
                  if (h.dial == null || h.on("plain")) {
                    h.toast("Show the dial landscape in Appearance");
                    return;
                  }
                  h.dial.preview(i);
                }));
    o.add(
        "Weather data · Open-Meteo ↗",
        () ->
            h.start(
                new android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://open-meteo.com/"))));
    o.showMenu("Dial weather");
  }
}
