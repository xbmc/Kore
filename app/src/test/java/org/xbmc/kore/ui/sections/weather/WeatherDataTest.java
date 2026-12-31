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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

public class WeatherDataTest {
    private static Map<String, String> empty() {
        // Kodi answers every asked label, unset ones with ""
        Map<String, String> v = new HashMap<>();
        for (String label : WeatherData.labels()) v.put(label, "");
        // This one is always there
        v.put(WeatherData.KODI_UNIT, "°C");
        return v;
    }

    @Test
    public void labelsAreUniqueAndCoverHourlyAndDaily() {
        String[] labels = WeatherData.labels();
        assertEquals(labels.length, new HashSet<>(Arrays.asList(labels)).size());
        assertTrue(Arrays.asList(labels).contains("Window(Weather).Property(Hourly.24.Temperature)"));
        assertTrue(Arrays.asList(labels).contains("Window(Weather).Property(Daily.7.HighTemperature)"));
        assertTrue(Arrays.asList(labels).contains("Window(Weather).Property(Day6.HighTemp)"));
        assertTrue(Arrays.asList(labels).contains("Weather.Temperature"));
    }

    @Test
    public void nothingSetMeansNoData() {
        WeatherData w = WeatherData.from(empty());
        assertFalse(w.hasData());
        assertTrue(w.hours.isEmpty());
        assertTrue(w.days.isEmpty());
    }

    @Test
    public void readsCurrentHourlyAndDaily() {
        Map<String, String> v = empty();
        v.put("Weather.Temperature", "5°C");
        v.put(WeatherData.prop("Current.Condition"), "Cloudy");
        v.put(WeatherData.prop("Current.Temperature"), "5 °C");
        v.put(WeatherData.prop("Current.Humidity"), "80 %");
        v.put(WeatherData.prop("Current.OutlookIcon"), "26.png");
        v.put(WeatherData.prop("Location1"), "Wrocław");
        v.put(WeatherData.prop("Hourly.1.Time"), "14:00");
        v.put(WeatherData.prop("Hourly.1.Temperature"), "6 °C");
        v.put(WeatherData.prop("Hourly.2.Time"), "15:00");
        v.put(WeatherData.prop("Hourly.2.Temperature"), "7");
        v.put(WeatherData.prop("Daily.1.LongDay"), "Saturday");
        v.put(WeatherData.prop("Daily.1.HighTemperature"), "8 °C");
        v.put(WeatherData.prop("Daily.1.LowTemperature"), "1 °C");
        // Ignored, Daily.* is there
        v.put(WeatherData.prop("Day0.Title"), "Sat");

        WeatherData w = WeatherData.from(v);
        assertTrue(w.hasData());
        assertEquals("5°C", w.temperature);
        assertEquals("Cloudy", w.condition);
        assertEquals("80 %", w.humidity);
        assertEquals("Wrocław", w.location);
        assertEquals("26.png", w.icon);
        assertEquals(2, w.hours.size());
        assertEquals("6 °C", w.hours.get(0).temperature);
        assertEquals("7°", w.hours.get(1).temperature);
        assertEquals(1, w.days.size());
        assertEquals("Saturday", w.days.get(0).name);
        assertEquals("8 °C", w.days.get(0).high);
    }

    @Test
    public void fallsBackToOlderDayProperties() {
        Map<String, String> v = empty();
        v.put(WeatherData.prop("Current.Temperature"), "12");
        v.put(WeatherData.prop("Day0.Title"), "Today");
        v.put(WeatherData.prop("Day0.HighTemp"), "14");
        v.put(WeatherData.prop("Day0.LowTemp"), "-2");
        v.put(WeatherData.prop("Day0.OutlookIcon"), "na.png");

        WeatherData w = WeatherData.from(v);
        assertEquals("12°C", w.temperature);
        assertEquals(1, w.days.size());
        assertEquals("14°C", w.days.get(0).high);
        assertEquals("-2°C", w.days.get(0).low);
        assertNull(w.days.get(0).icon);
    }

    @Test
    public void notAvailableValuesAreEmpty() {
        Map<String, String> v = empty();
        v.put(WeatherData.prop("Current.Condition"), "N/A");
        v.put(WeatherData.prop("Current.UVIndex"), "  ");
        WeatherData w = WeatherData.from(v);
        assertNull(w.condition);
        assertNull(w.uvIndex);
        assertFalse(w.hasData());
    }

    @Test
    public void busyKodiIsNotWeather() {
        // What Kodi answers while fetching the first forecast, in English and in Polish
        for (String busy : new String[]{"Busy", "Zajęty"}) {
            Map<String, String> v = empty();
            v.put("Weather.Location", busy);
            v.put("Weather.Conditions", busy);
            v.put("Weather.Temperature", busy + "°C");
            WeatherData w = WeatherData.from(v);
            assertFalse(w.hasData());
            assertFalse(w.upToDate);
            assertNull(w.location);
            assertTrue(WeatherData.kodiLabelsBusy(v));
        }
    }

    @Test
    public void busyOnlyWhileFetching() {
        Map<String, String> v = empty();
        v.put("Weather.Temperature", "°C");
        assertFalse(WeatherData.kodiLabelsBusy(v));
        // An add-on without a temperature
        v.put("Weather.Conditions", "Cloudy");
        assertFalse(WeatherData.kodiLabelsBusy(v));
        v.put("Weather.Temperature", "5°C");
        assertFalse(WeatherData.kodiLabelsBusy(v));
    }

    @Test
    public void unitOnlyIsNotWeather() {
        // Without a weather add-on Kodi still adds the unit
        Map<String, String> v = empty();
        v.put("Weather.Temperature", "°C");
        assertFalse(WeatherData.from(v).hasData());
        // An add-on that delivered nothing: Kodi makes 0 of the missing temperature
        v.put("Weather.Temperature", "0°C");
        assertFalse(WeatherData.from(v).hasData());
    }

    @Test
    public void keepsPreviousForecastWhileKodiFetches() {
        Map<String, String> v = empty();
        v.put(WeatherData.KODI_UNIT, "°F");
        v.put("Weather.Conditions", "Busy");
        v.put("Weather.Temperature", "Busy°F");
        v.put(WeatherData.prop("Current.Condition"), "Cloudy");
        v.put(WeatherData.prop("Current.Temperature"), "39");
        WeatherData w = WeatherData.from(v);
        assertTrue(w.hasData());
        assertFalse(w.upToDate);
        assertEquals("Cloudy", w.condition);
        assertEquals("39°F", w.temperature);
        // Done
        v.put("Weather.Temperature", "41°F");
        w = WeatherData.from(v);
        assertTrue(w.upToDate);
        assertEquals("41°F", w.temperature);
    }

    /** What Kodi set to °F answers: it has converted these already, but only its own label says the unit */
    @Test
    public void everythingInKodisUnit() {
        Map<String, String> v = empty();
        v.put(WeatherData.KODI_UNIT, "°F");
        v.put("Weather.Temperature", "70°F");
        v.put(WeatherData.prop("Current.Temperature"), "70");
        v.put(WeatherData.prop("Current.FeelsLike"), "72");
        v.put(WeatherData.prop("Current.DewPoint"), "55");
        v.put(WeatherData.prop("Day0.Title"), "Today");
        v.put(WeatherData.prop("Day0.HighTemp"), "75");
        v.put(WeatherData.prop("Day0.LowTemp"), "50");
        WeatherData w = WeatherData.from(v);
        assertEquals("70°F", w.temperature);
        assertEquals("72°F", w.feelsLike);
        assertEquals("55°F", w.dewPoint);
        assertEquals("75°F", w.days.get(0).high);
        assertEquals("50°F", w.days.get(0).low);
        // Newer Kodis may add it themselves
        v.put(WeatherData.prop("Current.FeelsLike"), "72°F");
        assertEquals("72°F", WeatherData.from(v).feelsLike);
        // And if Kodi doesn't say, neither do we
        v.put(WeatherData.KODI_UNIT, "");
        assertEquals("55°", WeatherData.from(v).dewPoint);
    }

    /** Kodi makes 0 °C of what the add-on didn't set */
    @Test
    public void missingTemperaturesAreNotZero() {
        String[][] units = {{"°C", "21", "0"}, {"°F", "70", "32"}, {"K", "294", "273"}};
        for (String[] u : units) {
            Map<String, String> v = empty();
            v.put(WeatherData.KODI_UNIT, u[0]);
            v.put("Weather.Temperature", u[1] + u[0]);
            v.put(WeatherData.prop("Current.Temperature"), u[1]);
            v.put(WeatherData.prop("Current.FeelsLike"), u[2]);
            v.put(WeatherData.prop("Current.DewPoint"), u[2]);
            v.put(WeatherData.prop("Current.Humidity"), "60%");
            WeatherData w = WeatherData.from(v);
            assertEquals(u[1] + u[0], w.temperature);
            assertNull(u[0], w.dewPoint);
            assertNull(u[0], w.feelsLike);
            // Without the humidity nobody knows, so it's not shown either
            v.put(WeatherData.prop("Current.Humidity"), "");
            assertNull(u[0], WeatherData.from(v).dewPoint);
        }
    }

    /** In winter it's often really 0 °C */
    @Test
    public void realZerosStay() {
        String[][] units = {{"°C", "2", "0"}, {"°F", "36", "32"}, {"K", "275", "273"}};
        for (String[] u : units) {
            Map<String, String> v = empty();
            v.put(WeatherData.KODI_UNIT, u[0]);
            v.put("Weather.Temperature", u[1] + u[0]);
            v.put(WeatherData.prop("Current.Temperature"), u[1]);
            v.put(WeatherData.prop("Current.FeelsLike"), u[2]);
            v.put(WeatherData.prop("Current.DewPoint"), u[2]);
            v.put(WeatherData.prop("Current.Humidity"), "87%");
            WeatherData w = WeatherData.from(v);
            assertEquals(u[2] + u[0], w.dewPoint);
            assertEquals(u[2] + u[0], w.feelsLike);
        }
        assertEquals(12, WeatherData.dewPoint(20, 60), 0.1);
        assertEquals(-5.2, WeatherData.dewPoint(0, 68), 0.1);
    }

    /** An add-on without any days: Kodi still answers with seven of them, without a name and with 0 degrees */
    @Test
    public void daysWithoutANameAreNotThere() {
        Map<String, String> v = empty();
        v.put("Weather.Temperature", "5°C");
        v.put(WeatherData.prop("Current.Temperature"), "5");
        for (int d = 0; d < WeatherData.DAYS; d++) {
            v.put(WeatherData.prop("Day" + d + ".HighTemp"), "0");
            v.put(WeatherData.prop("Day" + d + ".LowTemp"), "0");
        }
        assertTrue(WeatherData.from(v).days.isEmpty());
    }

    @Test
    public void locationIsTheOneShown() {
        Map<String, String> v = empty();
        v.put(WeatherData.prop("Locations"), "2");
        v.put(WeatherData.prop("Location1"), "City A");
        v.put(WeatherData.prop("Location2"), "City B");
        // The add-on doesn't say which one it is
        assertNull(WeatherData.from(v).location);
        v.put(WeatherData.prop("Forecast.City"), "City B");
        assertEquals("City B", WeatherData.from(v).location);
        v.put(WeatherData.prop("Current.Location"), "City B centre");
        assertEquals("City B centre", WeatherData.from(v).location);
    }

    @Test
    public void onlyLocationNeedsNoCurrentLocation() {
        Map<String, String> v = empty();
        v.put(WeatherData.prop("Locations"), "1");
        v.put(WeatherData.prop("Location1"), "City A");
        assertEquals("City A", WeatherData.from(v).location);
    }

    @Test
    public void iconCodes() {
        assertEquals("☀️", WeatherIcons.emoji("32.png"));
        assertEquals("⛅", WeatherIcons.emoji("resource://resource.images.weathericons.default/30.png"));
        assertEquals("🌙", WeatherIcons.emoji("31"));
        assertEquals("", WeatherIcons.emoji("na.png"));
        assertEquals("", WeatherIcons.emoji("99.png"));
        assertEquals("", WeatherIcons.emoji(null));
        assertEquals(47, WeatherIcons.code("47.png"));
    }
}
