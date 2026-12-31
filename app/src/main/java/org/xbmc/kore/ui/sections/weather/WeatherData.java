/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.xbmc.kore.ui.sections.weather;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kodi's weather, as the weather add-on left it in the Weather window's properties (the same ones skins show):
 * Current.*, Hourly.1-24.*, Daily.1-7.*, and the older Day0-6.* that some add-ons set instead of Daily.*.
 * Pure Java, so it's unit tested.
 */
public final class WeatherData {
    public static final int HOURS = 24;
    public static final int DAYS = 7;

    /** Kodi's own weather labels, already converted to the units set in Kodi */
    static final String KODI_LOCATION = "Weather.Location";
    static final String KODI_TEMPERATURE = "Weather.Temperature";
    static final String KODI_CONDITIONS = "Weather.Conditions";
    /** The unit it converts temperatures to: "°C", "°F", "K"... */
    static final String KODI_UNIT = "System.TemperatureUnits";

    private static final Pattern NUMBER = Pattern.compile("-?\\d+([.,]\\d+)?");
    private static final Pattern DIGIT = Pattern.compile("\\d");

    /** How far the dew point is from what temperature and humidity say at most: all of them are rounded */
    private static final double DEW_POINT_OFF = 2;
    /** More than that is never between the temperature and what it feels like */
    private static final double FEELS_OFF = 15;

    public static final class Hour {
        public String time, date, temperature, outlook, icon, precipitation, wind, humidity, feelsLike;
    }

    public static final class Day {
        public String name, date, high, low, outlook, icon, precipitation, wind, windDirection;
    }

    public String location, condition, temperature, feelsLike, humidity, wind, uvIndex,
            precipitation, pressure, dewPoint, cloudiness, sunrise, sunset, updated, provider, icon;
    public final List<Hour> hours = new ArrayList<>();
    public final List<Day> days = new ArrayList<>();
    /** False while Kodi is still fetching, what's here is the previous forecast then */
    public boolean upToDate;

    static String prop(String name) {
        return "Window(Weather).Property(" + name + ")";
    }

    private static final String[] CURRENT = {"Condition", "Temperature", "FeelsLike", "Humidity", "Wind",
            "UVIndex", "Precipitation", "Pressure", "DewPoint", "Cloudiness", "OutlookIcon", "Location"};
    private static final String[] GENERAL = {"Location", "Locations", "Location1", "Updated", "Forecast.Updated",
            "WeatherProvider", "Today.Sunrise", "Today.Sunset", "Forecast.City"};
    private static final String[] HOURLY = {"Time", "ShortDate", "Temperature", "Outlook", "OutlookIcon",
            "Precipitation", "WindSpeed", "Humidity", "FeelsLike"};
    private static final String[] DAILY = {"LongDay", "ShortDay", "ShortDate", "HighTemperature", "LowTemperature",
            "Outlook", "OutlookIcon", "Precipitation", "WindSpeed", "WindDirection"};
    private static final String[] DAY_COMPAT = {"Title", "HighTemp", "LowTemp", "Outlook", "OutlookIcon"};

    /** Every info label to ask Kodi for (one XBMC.GetInfoLabels call) */
    public static String[] labels() {
        List<String> labels = new ArrayList<>();
        // Asking for Kodi's own labels also makes Kodi refresh the weather if it's stale
        Collections.addAll(labels, KODI_LOCATION, KODI_TEMPERATURE, KODI_CONDITIONS, KODI_UNIT);
        for (String p : CURRENT) labels.add(prop("Current." + p));
        for (String p : GENERAL) labels.add(prop(p));
        for (int h = 1; h <= HOURS; h++) for (String p : HOURLY) labels.add(prop("Hourly." + h + "." + p));
        for (int d = 1; d <= DAYS; d++) for (String p : DAILY) labels.add(prop("Daily." + d + "." + p));
        for (int d = 0; d < DAYS; d++) for (String p : DAY_COMPAT) labels.add(prop("Day" + d + "." + p));
        return labels.toArray(new String[0]);
    }

    public static WeatherData from(Map<String, String> v) {
        WeatherData w = new WeatherData();
        w.upToDate = kodiLabelsReady(v);
        // Location1 is just the first of the add-on's places, not the one shown, unless there's only one
        String locations = get(v, prop("Locations"));
        w.location = first(get(v, prop("Current.Location")), get(v, prop("Location")), get(v, prop("Forecast.City")),
                           locations == null || locations.equals("1") ? get(v, prop("Location1")) : null);
        w.condition = get(v, prop("Current.Condition"));
        // Add-ons set these temperatures in °C. Kodi converts them to its own unit and puts them back as bare numbers
        String unit = first(get(v, KODI_UNIT), "°");
        w.temperature = temperature(get(v, prop("Current.Temperature")), unit);
        // The same with the unit. But it's there without any weather, too
        if (w.temperature != null && w.upToDate) w.temperature = get(v, KODI_TEMPERATURE);
        w.feelsLike = temperature(get(v, prop("Current.FeelsLike")), unit);
        w.humidity = percent(get(v, prop("Current.Humidity")));
        w.wind = get(v, prop("Current.Wind"));
        w.uvIndex = get(v, prop("Current.UVIndex"));
        w.precipitation = get(v, prop("Current.Precipitation"));
        w.pressure = get(v, prop("Current.Pressure"));
        w.dewPoint = temperature(get(v, prop("Current.DewPoint")), unit);
        w.dropMissing();
        w.cloudiness = get(v, prop("Current.Cloudiness"));
        w.icon = get(v, prop("Current.OutlookIcon"));
        w.sunrise = get(v, prop("Today.Sunrise"));
        w.sunset = get(v, prop("Today.Sunset"));
        w.updated = first(get(v, prop("Forecast.Updated")), get(v, prop("Updated")));
        w.provider = get(v, prop("WeatherProvider"));

        for (int h = 1; h <= HOURS; h++) {
            String p = "Hourly." + h + ".";
            Hour hour = new Hour();
            hour.time = get(v, prop(p + "Time"));
            hour.temperature = temperature(get(v, prop(p + "Temperature")), "°");
            if (hour.time == null && hour.temperature == null) continue;
            hour.date = get(v, prop(p + "ShortDate"));
            hour.outlook = get(v, prop(p + "Outlook"));
            hour.icon = get(v, prop(p + "OutlookIcon"));
            hour.precipitation = get(v, prop(p + "Precipitation"));
            hour.wind = get(v, prop(p + "WindSpeed"));
            hour.humidity = percent(get(v, prop(p + "Humidity")));
            hour.feelsLike = temperature(get(v, prop(p + "FeelsLike")), "°");
            w.hours.add(hour);
        }

        for (int d = 1; d <= DAYS; d++) {
            String p = "Daily." + d + ".";
            Day day = new Day();
            day.name = first(get(v, prop(p + "LongDay")), get(v, prop(p + "ShortDay")));
            day.high = temperature(get(v, prop(p + "HighTemperature")), "°");
            day.low = temperature(get(v, prop(p + "LowTemperature")), "°");
            if (day.name == null && day.high == null && day.low == null) continue;
            day.date = get(v, prop(p + "ShortDate"));
            day.outlook = get(v, prop(p + "Outlook"));
            day.icon = get(v, prop(p + "OutlookIcon"));
            day.precipitation = get(v, prop(p + "Precipitation"));
            day.wind = get(v, prop(p + "WindSpeed"));
            day.windDirection = get(v, prop(p + "WindDirection"));
            w.days.add(day);
        }
        // Add-ons that only set the older DayN.* properties. Kodi converts the temperatures there as well, and makes 0 of
        // missing ones, also for days that aren't there at all
        if (w.days.isEmpty()) {
            for (int d = 0; d < DAYS; d++) {
                String p = "Day" + d + ".";
                Day day = new Day();
                day.name = get(v, prop(p + "Title"));
                if (day.name == null) continue;
                day.high = temperature(get(v, prop(p + "HighTemp")), unit);
                day.low = temperature(get(v, prop(p + "LowTemp")), unit);
                day.outlook = get(v, prop(p + "Outlook"));
                day.icon = get(v, prop(p + "OutlookIcon"));
                w.days.add(day);
            }
        }
        return w;
    }

    /**
     * Kodi makes 0 °C of a temperature the add-on didn't set. So a feels-like temperature or a dew point of 0 °C only
     * stays if it can be true
     */
    private void dropMissing() {
        Double now = celsius(temperature), feels = celsius(feelsLike), dew = celsius(dewPoint);
        if (isZero(feels) && (now == null || Math.abs(now) > FEELS_OFF)) feelsLike = null;
        if (isZero(dew)) {
            Double humid = number(humidity);
            if (now == null || humid == null || humid <= 0 || Math.abs(dewPoint(now, humid)) > DEW_POINT_OFF) dewPoint = null;
        }
    }

    /** Magnus formula, everything in °C and % */
    static double dewPoint(double temperature, double humidity) {
        double g = Math.log(humidity / 100) + 17.62 * temperature / (243.12 + temperature);
        return 243.12 * g / (17.62 - g);
    }

    /** Kodi rounds to whole degrees in its own unit: 0 °C is 32 °F or 273 K */
    private static boolean isZero(Double celsius) {
        return celsius != null && Math.abs(celsius) < 0.3;
    }

    /** Null if it's in one of the units nobody uses, or no temperature at all */
    static Double celsius(String temperature) {
        Double t = number(temperature);
        if (t == null) return null;
        if (temperature.endsWith("°C")) return t;
        if (temperature.endsWith("°F")) return (t - 32) / 1.8;
        return temperature.endsWith("K") ? t - 273.15 : null;
    }

    private static Double number(String value) {
        if (value == null) return null;
        Matcher m = NUMBER.matcher(value);
        return m.find() ? Double.valueOf(m.group().replace(',', '.')) : null;
    }

    /** Whether Kodi has any weather to show (a weather add-on is set up and has fetched something) */
    public boolean hasData() {
        return condition != null || temperature != null || !hours.isEmpty() || !days.isEmpty();
    }

    /**
     * Whether Kodi's own labels hold weather. While fetching, Kodi answers all of them with a translated "Busy", and
     * always adds the unit to the temperature: "Busy°C", or just "°C" without any weather
     */
    static boolean kodiLabelsReady(Map<String, String> v) {
        String t = get(v, KODI_TEMPERATURE);
        return t != null && DIGIT.matcher(t).find();
    }

    /** Whether Kodi is fetching right now, see above */
    static boolean kodiLabelsBusy(Map<String, String> v) {
        String t = get(v, KODI_TEMPERATURE), c = get(v, KODI_CONDITIONS);
        return t != null && c != null && !kodiLabelsReady(v) && t.startsWith(c);
    }

    /** A bare number gets the given unit, anything else (e.g. "5 °C") is shown as Kodi has it */
    static String temperature(String value, String unit) {
        if (value == null) return null;
        return NUMBER.matcher(value).matches() ? value + unit : value;
    }

    static String percent(String value) {
        if (value == null) return null;
        return NUMBER.matcher(value).matches() ? value + " %" : value;
    }

    /** Kodi answers unknown/unset labels with an empty string, and some add-ons write "N/A" or "na" */
    static String get(Map<String, String> v, String key) {
        String s = v.get(key);
        if (s == null) return null;
        s = s.trim();
        if (s.isEmpty() || s.equalsIgnoreCase("n/a") || s.equalsIgnoreCase("na") || s.equals("None") ||
            s.equals("na.png") || s.equals(key)) return null;
        return s;
    }

    private static String first(String... values) {
        for (String s : values) if (s != null) return s;
        return null;
    }
}
