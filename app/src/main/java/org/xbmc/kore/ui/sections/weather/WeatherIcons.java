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

/**
 * Kodi's weather icon codes (the OutlookIcon "28.png" numbers, the old Weather Channel set every Kodi weather
 * add-on uses) as emoji, so the phone needs no icon pack
 */
public final class WeatherIcons {
    private WeatherIcons() { }

    private static final String[] EMOJI = {
            "🌪️", // 0 tornado
            "🌀", // 1 tropical storm
            "🌀", // 2 hurricane
            "⛈️", // 3 severe thunderstorms
            "⛈️", // 4 thunderstorms
            "🌨️", // 5 rain and snow
            "🌨️", // 6 rain and sleet
            "🌨️", // 7 snow and sleet
            "🌧️", // 8 freezing drizzle
            "🌦️", // 9 drizzle
            "🌧️", // 10 freezing rain
            "🌧️", // 11 showers
            "🌧️", // 12 showers
            "🌨️", // 13 snow flurries
            "🌨️", // 14 light snow showers
            "🌨️", // 15 blowing snow
            "❄️", // 16 snow
            "🌨️", // 17 hail
            "🌨️", // 18 sleet
            "🌫️", // 19 dust
            "🌫️", // 20 fog
            "🌫️", // 21 haze
            "🌫️", // 22 smoke
            "💨", // 23 blustery
            "💨", // 24 windy
            "🥶", // 25 cold
            "☁️", // 26 cloudy
            "☁️", // 27 mostly cloudy (night)
            "🌥️", // 28 mostly cloudy (day)
            "☁️", // 29 partly cloudy (night)
            "⛅", // 30 partly cloudy (day)
            "🌙", // 31 clear (night)
            "☀️", // 32 sunny
            "🌙", // 33 fair (night)
            "🌤️", // 34 fair (day)
            "🌨️", // 35 rain and hail
            "🌡️", // 36 hot
            "⛈️", // 37 isolated thunderstorms
            "⛈️", // 38 scattered thunderstorms
            "⛈️", // 39 scattered thunderstorms
            "🌦️", // 40 scattered showers
            "❄️", // 41 heavy snow
            "🌨️", // 42 scattered snow showers
            "❄️", // 43 heavy snow
            "⛅", // 44 partly cloudy
            "⛈️", // 45 thundershowers
            "🌨️", // 46 snow showers
            "⛈️", // 47 isolated thundershowers
    };

    /** @param outlookIcon "28.png", a path ending in it, or just "28"; anything else gives an empty string */
    public static String emoji(String outlookIcon) {
        int code = code(outlookIcon);
        return code >= 0 && code < EMOJI.length ? EMOJI[code] : "";
    }

    static int code(String outlookIcon) {
        if (outlookIcon == null) return -1;
        String s = outlookIcon.trim();
        int slash = Math.max(s.lastIndexOf('/'), s.lastIndexOf('\\'));
        if (slash >= 0) s = s.substring(slash + 1);
        int dot = s.indexOf('.');
        if (dot >= 0) s = s.substring(0, dot);
        if (s.isEmpty() || s.length() > 3) return -1;
        for (int i = 0; i < s.length(); i++) if (!Character.isDigit(s.charAt(i))) return -1;
        return Integer.parseInt(s);
    }
}
