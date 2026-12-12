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
