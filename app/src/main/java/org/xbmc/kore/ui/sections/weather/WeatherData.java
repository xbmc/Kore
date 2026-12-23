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

    private static final Pattern NUMBER = Pattern.compile("-?\\d+([.,]\\d+)?");
    private static final Pattern DIGIT = Pattern.compile("\\d");

    public static final class Hour {
        public String time, date, temperature, outlook, icon, precipitation, wind, humidity, feelsLike;
    }

    public static final class Day {
        public String name, date, high, low, outlook, icon, precipitation, wind, windDirection;
    }

    public String location, condition, temperature, feelsLike, humidity, wind, windDirection, uvIndex,
            precipitation, pressure, dewPoint, cloudiness, sunrise, sunset, updated, provider, icon;
    public final List<Hour> hours = new ArrayList<>();
    public final List<Day> days = new ArrayList<>();
    /** False while Kodi is still fetching, what's here is the previous forecast then */
    public boolean upToDate;

    static String prop(String name) {
        return "Window(Weather).Property(" + name + ")";
    }

    private static final String[] CURRENT = {"Condition", "Temperature", "FeelsLike", "Humidity", "Wind",
            "WindDirection", "UVIndex", "Precipitation", "Pressure", "DewPoint", "Cloudiness", "OutlookIcon",
            "Location"};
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
        Collections.addAll(labels, KODI_LOCATION, KODI_TEMPERATURE, KODI_CONDITIONS);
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
        // Kodi's label is this property converted to Kodi's units (a missing one becomes 0). The property itself is
        // °C by convention (or already has a unit)
        w.temperature = temperature(get(v, prop("Current.Temperature")), "°C");
        if (w.temperature != null && w.upToDate) w.temperature = get(v, KODI_TEMPERATURE);
        w.feelsLike = temperature(get(v, prop("Current.FeelsLike")), "°C");
        w.humidity = percent(get(v, prop("Current.Humidity")));
        w.wind = get(v, prop("Current.Wind"));
        w.windDirection = get(v, prop("Current.WindDirection"));
        w.uvIndex = get(v, prop("Current.UVIndex"));
        w.precipitation = get(v, prop("Current.Precipitation"));
        w.pressure = get(v, prop("Current.Pressure"));
        w.dewPoint = temperature(get(v, prop("Current.DewPoint")), "°C");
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
        // Add-ons that only set the older DayN.* properties (temperatures in °C there)
        if (w.days.isEmpty()) {
            for (int d = 0; d < DAYS; d++) {
                String p = "Day" + d + ".";
                Day day = new Day();
                day.name = get(v, prop(p + "Title"));
                day.high = temperature(get(v, prop(p + "HighTemp")), "°C");
                day.low = temperature(get(v, prop(p + "LowTemp")), "°C");
                if (day.name == null && day.high == null && day.low == null) continue;
                day.outlook = get(v, prop(p + "Outlook"));
                day.icon = get(v, prop(p + "OutlookIcon"));
                w.days.add(day);
            }
        }
        return w;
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
