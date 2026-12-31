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

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostConnection;
import org.xbmc.kore.host.HostInfo;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.GenericApiMethod;
import org.xbmc.kore.jsonrpc.method.XBMC;
import org.xbmc.kore.utils.UIUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Chooses Kodi's weather add-on and location, with standard JSON-RPC only, so it works with any weather
 * add-on. Every answer from Kodi is shown on the phone, since the TV may be out of sight.
 *
 * What JSON-RPC allows: listing weather add-ons (Addons.GetAddons), enabling one (Addons.SetAddonEnabled), choosing it
 * (Settings.SetSettingValue weather.addon) and the location setting (weather.currentlocation). It can't install
 * add-ons or reach their own settings, so for those Kodi's own screens are opened on the TV.
 *
 * About the location: Kodi up to 21 fetches the location in weather.currentlocation, but only re-fetches when the
 * weather add-on setting changes, so after saving the location the add-on setting is switched off and back on.
 * Kodi 22 keeps the location to itself and only changes it from its Weather screen (it even writes its own value back
 * to the setting), so there the Weather screen is opened on the TV instead.
 */
public final class WeatherProviderPicker {
    public static final String WEATHER_ADDON_TYPE = "xbmc.python.weather";
    public static final String SETTING_ADDON = "weather.addon";
    public static final String SETTING_LOCATION = "weather.currentlocation";
    private static final String ADDON_BROWSER_WINDOW = "addonbrowser";
    /** Kodi's add-on browser at the weather category of all repositories */
    private static final String ADDON_BROWSER_PATH = "addons://all/" + WEATHER_ADDON_TYPE + "/";
    private static final String WEATHER_WINDOW = "weather";
    /** The first Kodi that keeps the weather location to itself */
    private static final int KODI_OWN_LOCATION = 22;

    static final String PROP_LOCATIONS = "Window(Weather).Property(Locations)";
    static final String PROP_UPDATED = "Window(Weather).Property(Updated)";
    private static final String PROP_TEMPERATURE = "Window(Weather).Property(Current.Temperature)";

    /** How long to watch for the add-on's answer after a change */
    private static final int WATCH_TRIES = 15;
    private static final long WATCH_DELAY_MS = 2000;
    /** Gap between switching the add-on setting off and on again, so Kodi's first refresh is over */
    private static final long REAPPLY_GAP_MS = 2000;
    /** Without switching it back on, Kodi would be left without a weather add-on */
    private static final int SWITCH_BACK_TRIES = 5;
    private static final long WINDOW_CHECK_DELAY_MS = 1500;

    private final Fragment fragment;
    private final Context appContext;
    @Nullable private final Runnable onChanged;
    /**
     * Its own connection to the Kodi it was opened for. The shared one follows the host chosen in the app, so after a
     * switch the rest of a change (like switching the add-on back on) would reach the other Kodi
     */
    @Nullable private final HostConnection connection;
    private final int hostId;
    /** Counts the changes per host: if there's a newer one, one that still waits for Kodi is dropped */
    private static final Map<Integer, Integer> changes = new HashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** A weather add-on installed on Kodi */
    static final class Provider {
        final String id, name, thumbnail;
        final boolean enabled;

        Provider(String id, String name, String thumbnail, boolean enabled) {
            this.id = id;
            this.name = TextUtils.isEmpty(name) ? id : name;
            this.thumbnail = thumbnail;
            this.enabled = enabled;
        }
    }

    private WeatherProviderPicker(Fragment fragment, @Nullable Runnable onChanged) {
        this.fragment = fragment;
        this.appContext = fragment.requireContext().getApplicationContext();
        this.onChanged = onChanged;
        HostInfo hostInfo = HostManager.getInstance(appContext).getHostInfo();
        this.hostId = hostInfo == null ? -1 : hostInfo.getId();
        this.connection = hostInfo == null ? null : new HostConnection(hostInfo);
        // HTTP keeps no socket open, so there's nothing to close afterwards
        if (connection != null) connection.setProtocol(HostConnection.PROTOCOL_HTTP);
    }

    /**
     * Lists Kodi's weather add-ons to choose from (or explains how to get one)
     * @param onChanged Called after Kodi switched the add-on or location and had time to fetch the weather
     */
    public static void show(Fragment fragment, @Nullable Runnable onChanged) {
        new WeatherProviderPicker(fragment, onChanged).load();
    }

    /** Opens Kodi's add-on browser at the weather add-ons on the TV, and says what Kodi shows then */
    public static void openAddonBrowser(Fragment fragment) {
        new WeatherProviderPicker(fragment, null).activateWindow(ADDON_BROWSER_WINDOW, ADDON_BROWSER_PATH);
    }

    /** Lists the current add-on's locations to choose from */
    public static void showLocations(Fragment fragment, @Nullable Runnable onChanged) {
        new WeatherProviderPicker(fragment, onChanged).loadLocations();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Provider

    private void load() {
        final List<Provider> providers = new ArrayList<>();
        final String[] current = {null};
        final String[] error = {null};
        final int[] left = {2};
        final Runnable both = () -> {
            if (--left[0] > 0 || !alive()) return;
            if (error[0] != null) {
                say(appContext.getString(R.string.weather_providers_error, error[0]));
            } else if (providers.isEmpty()) {
                explainNoneInstalled();
            } else {
                showProviders(providers, current[0]);
            }
        };
        rpc(new GenericApiMethod("Addons.GetAddons").param("type", WEATHER_ADDON_TYPE)
                    .params("properties", "name", "thumbnail", "enabled"), new Answer() {
            @Override
            public void ok(JsonNode result) {
                for (JsonNode a : result.path("addons")) {
                    providers.add(new Provider(a.path("addonid").asText(), a.path("name").asText(null),
                                               a.path("thumbnail").asText(null), a.path("enabled").asBoolean(true)));
                }
                both.run();
            }

            @Override
            public void failed(String description) {
                error[0] = description;
                both.run();
            }
        });
        getSetting(SETTING_ADDON, value -> {
            current[0] = value;
            both.run();
        });
    }

    private void explainNoneInstalled() {
        new MaterialAlertDialogBuilder(fragment.requireContext())
                .setTitle(R.string.weather_none_installed_title)
                .setMessage(R.string.weather_none_installed)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.weather_open_on_tv,
                                   (d, w) -> activateWindow(ADDON_BROWSER_WINDOW, ADDON_BROWSER_PATH))
                .show();
    }

    private void showProviders(final List<Provider> providers, @Nullable final String currentId) {
        final Context context = fragment.requireContext();
        final HostManager hostManager = HostManager.getInstance(context);
        final int size = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 40,
                                                         context.getResources().getDisplayMetrics());
        ArrayAdapter<Provider> adapter = new ArrayAdapter<Provider>(context, R.layout.item_weather_provider,
                                                                    providers) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View row, @NonNull ViewGroup parent) {
                if (row == null) {
                    row = LayoutInflater.from(context).inflate(R.layout.item_weather_provider, parent, false);
                }
                Provider p = providers.get(position);
                boolean inUse = p.id.equals(currentId);
                ((TextView) row.findViewById(R.id.provider_name)).setText(p.name);
                String state = inUse ? context.getString(R.string.weather_provider_in_use)
                                     : !p.enabled ? context.getString(R.string.weather_provider_disabled)
                                                  : p.id;
                ((TextView) row.findViewById(R.id.provider_state)).setText(state);
                row.findViewById(R.id.provider_check).setVisibility(inUse ? View.VISIBLE : View.INVISIBLE);
                ImageView thumbnail = row.findViewById(R.id.provider_thumbnail);
                // Rows are reused, the previous provider's picture may still be on its way
                hostManager.getPicasso().cancelRequest(thumbnail);
                UIUtils.loadImageWithCharacterAvatar(context, hostManager, p.thumbnail, p.name,
                                                     thumbnail, size, size);
                return row;
            }
        };

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.weather_provider_title)
                .setAdapter(adapter, (d, which) -> choose(providers.get(which), currentId))
                .setNegativeButton(R.string.close, null)
                .setPositiveButton(R.string.weather_provider_more,
                                   (d, w) -> activateWindow(ADDON_BROWSER_WINDOW, ADDON_BROWSER_PATH));
        if (!TextUtils.isEmpty(currentId)) {
            builder.setNeutralButton(R.string.weather_location_button, (d, w) -> loadLocations());
        }
        builder.show();
    }

    private void choose(final Provider p, @Nullable String currentId) {
        if (!alive()) return;
        if (p.id.equals(currentId) && p.enabled) {
            say(appContext.getString(R.string.weather_provider_same, p.name));
            return;
        }
        if (p.enabled) {
            setProvider(p);
            return;
        }
        rpc(new GenericApiMethod("Addons.SetAddonEnabled").param("addonid", p.id).param("enabled", true), new Answer() {
            @Override
            public void ok(JsonNode result) { setProvider(p); }

            @Override
            public void failed(String description) {
                say(appContext.getString(R.string.weather_enable_error, p.name, description));
            }
        });
    }

    private void setProvider(final Provider p) {
        final Value notSwitched =
                description -> say(appContext.getString(R.string.weather_provider_error, p.name, description));
        // What Kodi shows now, to tell the new add-on's answer from the old weather
        snapshotWhenIdle(before -> rpc(new GenericApiMethod("Settings.SetSettingValue").param("setting", SETTING_ADDON)
                                                                   .param("value", p.id), new Answer() {
            @Override
            public void ok(JsonNode result) {
                if (!result.asBoolean(false)) {
                    say(appContext.getString(R.string.weather_provider_refused, p.name, result.toString()));
                    return;
                }
                say(appContext.getString(R.string.weather_provider_set, p.name));
                watch(before, (now, fresh) -> {
                    if (fresh) {
                        sayWithLocations(appContext.getString(R.string.weather_fetched, p.name, now.summary()));
                    } else {
                        say(appContext.getString(R.string.weather_not_fetched, p.name));
                    }
                });
            }

            @Override
            public void failed(String description) { notSwitched.value(description); }
        }), notSwitched);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Location

    private void loadLocations() {
        if (!alive()) return;
        new XBMC.GetInfoLabels(PROP_LOCATIONS, "Weather.plugin").execute(
                connection, new ApiCallback<Map<String, String>>() {
                    @Override
                    public void onSuccess(Map<String, String> result) {
                        if (!alive()) return;
                        int count = parseInt(result.get(PROP_LOCATIONS));
                        String provider = result.get("Weather.plugin");
                        if (count < 1) {
                            explainNoLocations(provider);
                        } else {
                            loadLocationNames(count);
                        }
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        say(appContext.getString(R.string.weather_locations_error, description));
                    }
                }, handler);
    }

    private void explainNoLocations(@Nullable String provider) {
        new MaterialAlertDialogBuilder(fragment.requireContext())
                .setTitle(R.string.weather_location_title)
                .setMessage(appContext.getString(R.string.weather_no_locations,
                                                 TextUtils.isEmpty(provider) ? "?" : provider))
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void loadLocationNames(final int count) {
        String[] labels = new String[count];
        for (int i = 0; i < count; i++) labels[i] = locationLabel(i + 1);
        new XBMC.GetInfoLabels(labels).execute(connection, new ApiCallback<Map<String, String>>() {
            @Override
            public void onSuccess(final Map<String, String> result) {
                if (!alive()) return;
                final String[] names = new String[count];
                for (int i = 0; i < count; i++) {
                    String name = result.get(locationLabel(i + 1));
                    names[i] = TextUtils.isEmpty(name) ? appContext.getString(R.string.weather_location_n, i + 1)
                                                       : name;
                }
                getSetting(SETTING_LOCATION, current -> kodiMajorVersion(version -> {
                    if (alive()) showLocations(names, parseInt(current), version);
                }));
            }

            @Override
            public void onError(int errorCode, String description) {
                say(appContext.getString(R.string.weather_locations_error, description));
            }
        }, handler);
    }

    private void showLocations(final String[] names, int current, final int kodiVersion) {
        new MaterialAlertDialogBuilder(fragment.requireContext())
                .setTitle(R.string.weather_location_title)
                .setSingleChoiceItems(names, current >= 1 && current <= names.length ? current - 1 : -1,
                                      (d, which) -> {
                    d.dismiss();
                    if (which + 1 == current) {
                        say(appContext.getString(R.string.weather_location_same, names[which]));
                    } else if (kodiVersion >= KODI_OWN_LOCATION) {
                        explainLocationOnTv(kodiVersion);
                    } else {
                        setLocation(which + 1, names[which]);
                    }
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void explainLocationOnTv(int kodiVersion) {
        new MaterialAlertDialogBuilder(fragment.requireContext())
                .setTitle(R.string.weather_location_title)
                .setMessage(appContext.getString(R.string.weather_location_on_tv, kodiVersion))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.weather_open_on_tv, (d, w) -> activateWindow(WEATHER_WINDOW, null))
                .show();
    }

    private void setLocation(final int number, final String name) {
        if (!alive()) return;
        final Value notSaved = description -> say(appContext.getString(R.string.weather_location_error, description));
        snapshotWhenIdle(before -> rpc(new GenericApiMethod("Settings.SetSettingValue")
                                               .param("setting", SETTING_LOCATION).param("value", number), new Answer() {
            @Override
            public void ok(JsonNode result) {
                if (!result.asBoolean(false)) {
                    say(appContext.getString(R.string.weather_location_refused, name, result.toString()));
                    return;
                }
                say(appContext.getString(R.string.weather_location_saved, name));
                reapplyProvider(() -> watch(before, (now, fresh) -> say(fresh
                        ? appContext.getString(R.string.weather_location_shown, now.summary())
                        : appContext.getString(R.string.weather_location_later, name))));
            }

            @Override
            public void failed(String description) { notSaved.value(description); }
        }), notSaved);
    }

    /**
     * Kodi up to 21 only fetches again when the add-on setting changes: off and on again, then it fetches the
     * location just saved
     */
    private void reapplyProvider(final Runnable then) {
        getSetting(SETTING_ADDON, id -> {
            if (TextUtils.isEmpty(id)) {
                then.run();
                return;
            }
            // Also after an error: Kodi may have switched it off and only the answer got lost
            final Runnable switchBack = () -> handler.postDelayed(() -> switchBackTo(id, SWITCH_BACK_TRIES, then),
                                                                  REAPPLY_GAP_MS);
            rpc(new GenericApiMethod("Settings.SetSettingValue").param("setting", SETTING_ADDON).param("value", ""),
                new Answer() {
                    @Override
                    public void ok(JsonNode result) { switchBack.run(); }

                    @Override
                    public void failed(String description) { switchBack.run(); }
                });
        });
    }

    private void switchBackTo(final String id, final int triesLeft, final Runnable then) {
        final Value retryOrSay = description -> {
            if (triesLeft > 1) {
                handler.postDelayed(() -> switchBackTo(id, triesLeft - 1, then), REAPPLY_GAP_MS);
            } else {
                say(appContext.getString(R.string.weather_reapply_error, id, description));
            }
        };
        rpc(new GenericApiMethod("Settings.GetSettingValue").param("setting", SETTING_ADDON), new Answer() {
            @Override
            public void ok(JsonNode current) {
                if (!current.path("value").asText("").isEmpty()) {
                    // Never switched off, or chosen meanwhile (here, on the TV or on another phone): that one stays.
                    // Only a choice in the instant between this answer and the change below is missed, Kodi has no
                    // way to do both at once
                    then.run();
                    return;
                }
                rpc(new GenericApiMethod("Settings.SetSettingValue").param("setting", SETTING_ADDON)
                                                                    .param("value", id), new Answer() {
                    @Override
                    public void ok(JsonNode result) {
                        if (result.asBoolean(false)) then.run();
                        else retryOrSay.value(result.toString());
                    }

                    @Override
                    public void failed(String description) { retryOrSay.value(description); }
                });
            }

            @Override
            public void failed(String description) { retryOrSay.value(description); }
        });
    }

    private static String locationLabel(int number) {
        return "Window(Weather).Property(Location" + number + ")";
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Watching for the add-on's answer

    /** What Kodi shows for the weather at one moment, nothing while it's fetching */
    static final class Snapshot {
        final String location, temperature, conditions, updated;
        final boolean busy;

        Snapshot(Map<String, String> v) {
            busy = WeatherData.kodiLabelsBusy(v);
            boolean ready = WeatherData.kodiLabelsReady(v);
            location = ready ? WeatherData.get(v, WeatherData.KODI_LOCATION) : null;
            // Kodi turns a missing temperature into 0
            temperature = ready && WeatherData.get(v, PROP_TEMPERATURE) != null
                          ? WeatherData.get(v, WeatherData.KODI_TEMPERATURE) : null;
            conditions = ready ? WeatherData.get(v, WeatherData.KODI_CONDITIONS) : null;
            updated = v.get(PROP_UPDATED);
        }

        boolean hasWeather() { return !TextUtils.isEmpty(temperature) || !TextUtils.isEmpty(conditions); }

        boolean sameAs(Snapshot o) {
            return TextUtils.equals(location, o.location) && TextUtils.equals(temperature, o.temperature) &&
                   TextUtils.equals(conditions, o.conditions) && TextUtils.equals(updated, o.updated);
        }

        String summary() {
            List<String> parts = new ArrayList<>();
            for (String s : new String[]{location, temperature, conditions}) if (!TextUtils.isEmpty(s)) parts.add(s);
            return TextUtils.join(" · ", parts);
        }
    }

    private interface SnapshotTaken { void taken(Snapshot snapshot); }
    /** There's always a snapshot if it's fresh */
    private interface Watched { void done(@Nullable Snapshot now, boolean fresh); }

    /** @param failed Called instead if Kodi didn't answer, which says nothing about its weather */
    private void snapshot(final SnapshotTaken taken, final Value failed) {
        // Asking for Weather.* labels also makes Kodi start a pending fetch
        new XBMC.GetInfoLabels(WeatherData.KODI_LOCATION, WeatherData.KODI_TEMPERATURE,
                                          WeatherData.KODI_CONDITIONS, PROP_TEMPERATURE, PROP_UPDATED)
                .execute(connection, new ApiCallback<Map<String, String>>() {
                    @Override
                    public void onSuccess(Map<String, String> result) { taken.taken(new Snapshot(result)); }

                    @Override
                    public void onError(int errorCode, String description) { failed.value(description); }
                }, handler);
    }

    /**
     * Takes the snapshot before a change, once Kodi isn't fetching any more. A fetch that's still running would end
     * after the change, with the old add-on's or location's weather, and Kodi asks again only half an hour later
     */
    private void snapshotWhenIdle(final SnapshotTaken taken, final Value failed) {
        final int change = changes.merge(hostId, 1, Integer::sum);
        final int[] left = {WATCH_TRIES};
        final Runnable[] look = new Runnable[1];
        look[0] = () -> snapshot(now -> {
            if (change != changes.get(hostId)) return;
            if (!now.busy || left[0] <= 0) {
                taken.taken(now);
                return;
            }
            if (left[0]-- == WATCH_TRIES) say(appContext.getString(R.string.weather_fetching));
            handler.postDelayed(look[0], WATCH_DELAY_MS);
        }, failed);
        look[0].run();
    }

    /**
     * Looks at Kodi's weather every couple of seconds until it differs from before (or was cleared and came back),
     * or until giving up
     */
    private void watch(final Snapshot before, final Watched watched) {
        final int[] left = {WATCH_TRIES};
        final boolean[] sawEmpty = {false};
        final Runnable[] look = new Runnable[1];
        final Watched doneOrAgain = (now, fresh) -> {
            if (fresh || --left[0] <= 0) {
                watched.done(now, fresh);
                if (onChanged != null && alive()) onChanged.run();
            } else {
                handler.postDelayed(look[0], WATCH_DELAY_MS);
            }
        };
        look[0] = () -> snapshot(now -> {
            if (!now.hasWeather()) sawEmpty[0] = true;
            doneOrAgain.done(now, now.hasWeather() && (sawEmpty[0] || !now.sameAs(before)));
        }, description -> doneOrAgain.done(null, false));
        handler.postDelayed(look[0], WATCH_DELAY_MS);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Kodi's own screens

    /** Opens a Kodi window on the TV, then says which window and folder Kodi shows */
    private void activateWindow(String window, @Nullable String path) {
        if (!alive()) return;
        GenericApiMethod rpc = new GenericApiMethod("GUI.ActivateWindow").param("window", window);
        if (path != null) rpc.params("parameters", path);
        rpc(rpc, new Answer() {
            @Override
            public void ok(JsonNode result) {
                handler.postDelayed(WeatherProviderPicker.this::sayCurrentWindow, WINDOW_CHECK_DELAY_MS);
            }

            @Override
            public void failed(String description) {
                say(appContext.getString(R.string.weather_window_error, description));
            }
        });
    }

    private void sayCurrentWindow() {
        new XBMC.GetInfoLabels("System.CurrentWindow", "Container.FolderPath").execute(
                connection, new ApiCallback<Map<String, String>>() {
                    @Override
                    public void onSuccess(Map<String, String> result) {
                        List<String> parts = new ArrayList<>();
                        for (String s : new String[]{result.get("System.CurrentWindow"),
                                                     result.get("Container.FolderPath")}) {
                            if (!TextUtils.isEmpty(s)) parts.add(s);
                        }
                        say(appContext.getString(R.string.weather_window_shown, TextUtils.join(" · ", parts)));
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        say(appContext.getString(R.string.weather_window_opened));
                    }
                }, handler);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Plumbing

    private interface Answer {
        void ok(JsonNode result);
        void failed(String description);
    }

    private interface Value { void value(@Nullable String value); }
    private interface Version { void version(int major); }

    private void rpc(GenericApiMethod rpc, final Answer answer) {
        rpc.execute(connection, new ApiCallback<JsonNode>() {
            @Override
            public void onSuccess(JsonNode result) { answer.ok(result); }

            @Override
            public void onError(int errorCode, String description) { answer.failed(description); }
        }, handler);
    }

    /** A Kodi setting's value as text, null if Kodi didn't answer */
    private void getSetting(String setting, final Value value) {
        rpc(new GenericApiMethod("Settings.GetSettingValue").param("setting", setting), new Answer() {
            @Override
            public void ok(JsonNode result) {
                JsonNode v = result.path("value");
                value.value(v.isMissingNode() || v.isNull() ? null : v.asText());
            }

            @Override
            public void failed(String description) { value.value(null); }
        });
    }

    /** Kodi's major version. How to change the location depends on it, so if Kodi doesn't tell, only that is said */
    private void kodiMajorVersion(final Version version) {
        rpc(new GenericApiMethod("Application.GetProperties").params("properties", "version"), new Answer() {
            @Override
            public void ok(JsonNode result) {
                int major = result.path("version").path("major").asInt(0);
                if (major > 0) version.version(major);
                else failed(result.toString());
            }

            @Override
            public void failed(String description) {
                say(appContext.getString(R.string.weather_locations_error, description));
            }
        });
    }

    /** Whether the screen is still there, and still for the Kodi this was opened for */
    private boolean alive() {
        if (!fragment.isAdded() || fragment.getView() == null) return false;
        HostInfo current = HostManager.getInstance(appContext).getHostInfo();
        return current != null && current.getId() == hostId;
    }

    private void say(String message) {
        sayWith(message, false);
    }

    /** The message, with a button for the location when the add-on has more than one */
    private void sayWithLocations(String message) {
        sayWith(message, true);
    }

    private void sayWith(final String message, boolean offerLocations) {
        if (!alive()) {
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show();
            return;
        }
        final Snackbar snackbar = Snackbar.make(fragment.requireActivity().findViewById(android.R.id.content),
                                                message, Snackbar.LENGTH_LONG);
        TextView text = snackbar.getView().findViewById(com.google.android.material.R.id.snackbar_text);
        if (text != null) text.setMaxLines(6);
        if (!offerLocations) {
            snackbar.show();
            return;
        }
        new XBMC.GetInfoLabels(PROP_LOCATIONS).execute(
                connection, new ApiCallback<Map<String, String>>() {
                    @Override
                    public void onSuccess(Map<String, String> result) {
                        if (parseInt(result.get(PROP_LOCATIONS)) > 1 && alive()) {
                            snackbar.setDuration(8000);
                            snackbar.setAction(R.string.weather_location_button, v -> loadLocations());
                        }
                        snackbar.show();
                    }

                    @Override
                    public void onError(int errorCode, String description) { snackbar.show(); }
                }, handler);
    }

    static int parseInt(@Nullable String value) {
        if (value == null) return 0;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
