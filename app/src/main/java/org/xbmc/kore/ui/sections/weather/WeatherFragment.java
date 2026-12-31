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

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.AttrRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.TextViewCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.android.material.button.MaterialButton;

import org.xbmc.kore.R;
import org.xbmc.kore.host.HostManager;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.jsonrpc.GenericApiMethod;
import org.xbmc.kore.jsonrpc.method.XBMC;
import org.xbmc.kore.utils.UIUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Kodi's weather, read from what the weather add-on set for skins. Only has something to show when a
 * weather add-on is set up in Kodi (Settings > Services > Weather), which the status card checks: which add-on Kodi
 * uses and whether it delivered anything, with a way to fix it from here.
 */
public class WeatherFragment extends Fragment {
    /** Kodi fetches stale weather in the background when asked, so look again a few times */
    private static final int RETRIES = 5;
    private static final long RETRY_DELAY_MS = 2500;
    /** Re-read while shown, the add-on refreshes on its own schedule */
    private static final long REFRESH_MS = 10 * 60 * 1000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SwipeRefreshLayout refresh;
    private TextView empty, location, icon, temperature, condition, feelsLike, hourlyTitle, dailyTitle;
    private View currentCard, hourlyScroll, dailyCard;
    private LinearLayout details, hourly, daily;
    private int retriesLeft;
    private boolean everShown;
    /** The host the weather shown is from */
    private int shownHostId = -1;

    /** Kodi 22+; older Kodi only has the add-on's Updated property */
    private static final String KODI_LAST_UPDATED = "Weather.LastUpdated";
    private static final String KODI_IS_FETCHED = "Weather.IsFetched";
    /** The id of the weather add-on Kodi uses, empty if none */
    private static final String KODI_PLUGIN = "Weather.plugin";

    private enum Status { OK, NO_PROVIDER, NOT_FETCHED }

    private View statusCard;
    private ImageView statusThumbnail;
    private TextView statusProvider, statusState, statusUpdated;
    private MaterialButton statusAction;
    /** Only the latest load and status lookup get shown, and none after onPause */
    private int currentLoad, statusLookup;

    private final Runnable periodicRefresh = () -> load(false);

    private static final int MENU_PROVIDER = 1, MENU_LOCATION = 2;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        //noinspection deprecation
        setHasOptionsMenu(true);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        menu.add(Menu.NONE, MENU_PROVIDER, Menu.NONE, R.string.weather_provider_menu);
        menu.add(Menu.NONE, MENU_LOCATION, Menu.NONE, R.string.weather_location_menu);
        super.onCreateOptionsMenu(menu, inflater);
    }

    @SuppressWarnings("deprecation")
    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == MENU_PROVIDER) {
            WeatherProviderPicker.show(this, this::reload);
            return true;
        } else if (item.getItemId() == MENU_LOCATION) {
            WeatherProviderPicker.showLocations(this, this::reload);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_weather, container, false);
        refresh = root.findViewById(R.id.weather_refresh);
        empty = root.findViewById(R.id.weather_empty);
        currentCard = root.findViewById(R.id.weather_current_card);
        location = root.findViewById(R.id.weather_location);
        icon = root.findViewById(R.id.weather_icon);
        temperature = root.findViewById(R.id.weather_temperature);
        condition = root.findViewById(R.id.weather_condition);
        feelsLike = root.findViewById(R.id.weather_feels_like);
        details = root.findViewById(R.id.weather_details);
        hourlyTitle = root.findViewById(R.id.weather_hourly_title);
        hourlyScroll = root.findViewById(R.id.weather_hourly_scroll);
        hourly = root.findViewById(R.id.weather_hourly);
        dailyTitle = root.findViewById(R.id.weather_daily_title);
        dailyCard = root.findViewById(R.id.weather_daily_card);
        daily = root.findViewById(R.id.weather_daily);
        statusCard = root.findViewById(R.id.weather_status_card);
        statusThumbnail = root.findViewById(R.id.weather_status_thumbnail);
        statusProvider = root.findViewById(R.id.weather_status_provider);
        statusState = root.findViewById(R.id.weather_status_state);
        statusUpdated = root.findViewById(R.id.weather_status_updated);
        statusAction = root.findViewById(R.id.weather_status_action);
        statusAction.setOnClickListener(v -> WeatherProviderPicker.show(this, this::reload));
        refresh.setOnRefreshListener(() -> load(true));
        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        load(true);
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacksAndMessages(null);
        // Answers still on their way would start it all again
        currentLoad++;
        statusLookup++;
    }

    /** After a change in the picker, which may finish when this isn't shown any more (onResume loads anyway) */
    private void reload() {
        if (isResumed()) load(true);
    }

    private void load(boolean userAsked) {
        final int thisLoad = ++currentLoad;
        if (userAsked) retriesLeft = RETRIES;
        handler.removeCallbacks(periodicRefresh);
        HostManager hostManager = HostManager.getInstance(requireContext());
        if (hostManager.getHostInfo() == null) return;
        int hostId = hostManager.getHostInfo().getId();
        if (hostId != shownHostId) {
            // Coming back after switching hosts: this isn't the other Kodi's weather
            if (everShown) showMessage(getString(R.string.weather_fetching));
            everShown = false;
            shownHostId = hostId;
        }
        if (!everShown) refresh.setRefreshing(true);
        List<String> labels = new ArrayList<>(Arrays.asList(WeatherData.labels()));
        labels.add(KODI_LAST_UPDATED);
        labels.add(KODI_PLUGIN);
        new XBMC.GetInfoLabels(labels.toArray(new String[0]))
                .execute(hostManager.getConnection(), new ApiCallback<Map<String, String>>() {
                    @Override
                    public void onSuccess(Map<String, String> result) {
                        if (thisLoad != currentLoad || !isAdded() || getView() == null) return;
                        WeatherData data = WeatherData.from(result);
                        boolean complete = data.hasData() && data.upToDate;
                        if (complete) retriesLeft = RETRIES;
                        // Kodi may be fetching it right now (asking for Weather.* labels starts that)
                        boolean retry = !complete && !TextUtils.isEmpty(result.get(KODI_PLUGIN)) && retriesLeft-- > 0;
                        String lastUpdated = result.get(KODI_LAST_UPDATED);
                        String updated = !TextUtils.isEmpty(lastUpdated) ? lastUpdated : data.updated;
                        if (data.hasData()) {
                            refresh.setRefreshing(false);
                            show(data);
                            loadStatus(data, updated);
                        } else if (retry) {
                            if (!everShown) showMessage(getString(R.string.weather_fetching));
                        } else {
                            // Kodi has nothing (any more): the status card says why and offers a fix
                            refresh.setRefreshing(false);
                            everShown = false;
                            showMessage(null);
                            loadStatus(null, null);
                        }
                        handler.postDelayed(periodicRefresh, retry ? RETRY_DELAY_MS : REFRESH_MS);
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        if (thisLoad != currentLoad || !isAdded() || getView() == null) return;
                        refresh.setRefreshing(false);
                        if (!everShown) showMessage(getString(R.string.weather_error, description));
                        handler.postDelayed(periodicRefresh, REFRESH_MS);
                    }
                }, handler);
    }

    private void showMessage(@Nullable String message) {
        empty.setText(message);
        empty.setVisibility(message == null ? View.GONE : View.VISIBLE);
        currentCard.setVisibility(View.GONE);
        hourlyTitle.setVisibility(View.GONE);
        hourlyScroll.setVisibility(View.GONE);
        dailyTitle.setVisibility(View.GONE);
        dailyCard.setVisibility(View.GONE);
        if (message != null) statusCard.setVisibility(View.GONE);
    }

    private void show(WeatherData w) {
        everShown = true;
        empty.setVisibility(View.GONE);

        // Current
        setOrHide(location, w.location);
        icon.setText(WeatherIcons.emoji(w.icon));
        icon.setVisibility(TextUtils.isEmpty(icon.getText()) ? View.GONE : View.VISIBLE);
        setOrHide(temperature, w.temperature);
        setOrHide(condition, w.condition);
        setOrHide(feelsLike, w.feelsLike == null ? null : getString(R.string.weather_feels_like, w.feelsLike));

        details.removeAllViews();
        addDetail(R.string.weather_humidity, w.humidity);
        // "From NW at 7 mph": Kodi has put the direction in already
        addDetail(R.string.weather_wind, w.wind);
        addDetail(R.string.weather_precipitation, w.precipitation);
        addDetail(R.string.weather_cloudiness, w.cloudiness);
        addDetail(R.string.weather_pressure, w.pressure);
        addDetail(R.string.weather_dew_point, w.dewPoint);
        addDetail(R.string.weather_uv_index, w.uvIndex);
        addDetail(R.string.weather_sunrise, w.sunrise);
        addDetail(R.string.weather_sunset, w.sunset);
        details.setVisibility(details.getChildCount() == 0 ? View.GONE : View.VISIBLE);
        // Some add-ons may only have a forecast
        boolean hasCurrent = false;
        for (View v : new View[]{location, icon, temperature, condition, feelsLike, details}) {
            hasCurrent |= v.getVisibility() == View.VISIBLE;
        }
        currentCard.setVisibility(hasCurrent ? View.VISIBLE : View.GONE);

        // Hourly
        hourly.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        String lastDate = null;
        for (WeatherData.Hour h : w.hours) {
            View item = inflater.inflate(R.layout.item_weather_hour, hourly, false);
            ((TextView) item.findViewById(R.id.hour_time)).setText(h.time);
            // The date only where it changes, so the strip shows where tomorrow starts
            TextView date = item.findViewById(R.id.hour_date);
            boolean newDate = h.date != null && !h.date.equals(lastDate);
            date.setText(newDate ? h.date : null);
            date.setVisibility(newDate ? View.VISIBLE : View.INVISIBLE);
            if (h.date != null) lastDate = h.date;
            ((TextView) item.findViewById(R.id.hour_icon)).setText(WeatherIcons.emoji(h.icon));
            ((TextView) item.findViewById(R.id.hour_temperature)).setText(h.temperature);
            setOrHide(item.findViewById(R.id.hour_extra), lines(h.precipitation, h.wind));
            item.setContentDescription(join(h.time, h.temperature, h.outlook));
            hourly.addView(item);
        }
        boolean hasHours = hourly.getChildCount() > 0;
        hourlyTitle.setVisibility(hasHours ? View.VISIBLE : View.GONE);
        hourlyScroll.setVisibility(hasHours ? View.VISIBLE : View.GONE);

        // Daily
        daily.removeAllViews();
        for (int i = 0; i < w.days.size(); i++) {
            WeatherData.Day d = w.days.get(i);
            if (i > 0) daily.addView(divider());
            View item = inflater.inflate(R.layout.item_weather_day, daily, false);
            ((TextView) item.findViewById(R.id.day_icon)).setText(WeatherIcons.emoji(d.icon));
            ((TextView) item.findViewById(R.id.day_name)).setText(join(d.name, d.date));
            setOrHide(item.findViewById(R.id.day_outlook), d.outlook);
            String temps = d.high != null && d.low != null ? d.high + " / " + d.low : join(d.high, d.low);
            ((TextView) item.findViewById(R.id.day_temperatures)).setText(temps);
            setOrHide(item.findViewById(R.id.day_extra), lines(d.precipitation, join(d.wind, d.windDirection)));
            daily.addView(item);
        }
        boolean hasDays = daily.getChildCount() > 0;
        dailyTitle.setVisibility(hasDays ? View.VISIBLE : View.GONE);
        dailyCard.setVisibility(hasDays ? View.VISIBLE : View.GONE);
    }

    /**
     * The status card: which add-on Kodi uses (Settings weather.addon, its name and picture from
     * Addons.GetAddonDetails) and whether Kodi fetched anything with it (Weather.IsFetched)
     * @param data What Kodi shows, null if nothing
     * @param updated When the add-on last delivered, if known
     */
    private void loadStatus(@Nullable final WeatherData data, @Nullable final String updated) {
        final int lookup = ++statusLookup;
        final HostManager hostManager = HostManager.getInstance(requireContext());
        new GenericApiMethod("Settings.GetSettingValue").param("setting", WeatherProviderPicker.SETTING_ADDON)
                .execute(hostManager.getConnection(), new ApiCallback<JsonNode>() {
                    @Override
                    public void onSuccess(JsonNode result) {
                        if (lookup != statusLookup || !isAdded() || getView() == null) return;
                        final String id = result.path("value").asText("");
                        if (id.isEmpty()) {
                            showStatus(Status.NO_PROVIDER, null, null, data, updated);
                            return;
                        }
                        final String[] name = {id}, thumbnail = {null};
                        // If Kodi doesn't answer this one, having data says it too
                        final boolean[] fetched = {data != null};
                        final int[] left = {2};
                        final Runnable both = () -> {
                            if (--left[0] > 0 || lookup != statusLookup || !isAdded() || getView() == null) return;
                            boolean ok = fetched[0] && data != null;
                            showStatus(ok ? Status.OK : Status.NOT_FETCHED, name[0], thumbnail[0], data, updated);
                        };
                        new GenericApiMethod("Addons.GetAddonDetails").param("addonid", id).params("properties", "name", "thumbnail")
                                .execute(hostManager.getConnection(), new ApiCallback<JsonNode>() {
                                    @Override
                                    public void onSuccess(JsonNode details) {
                                        JsonNode addon = details.path("addon");
                                        if (!TextUtils.isEmpty(addon.path("name").asText(""))) {
                                            name[0] = addon.path("name").asText();
                                        }
                                        thumbnail[0] = addon.path("thumbnail").asText(null);
                                        both.run();
                                    }

                                    @Override
                                    public void onError(int errorCode, String description) { both.run(); }
                                }, handler);
                        new XBMC.GetInfoBooleans(KODI_IS_FETCHED)
                                .execute(hostManager.getConnection(), new ApiCallback<Map<String, Boolean>>() {
                                    @Override
                                    public void onSuccess(Map<String, Boolean> booleans) {
                                        fetched[0] = Boolean.TRUE.equals(booleans.get(KODI_IS_FETCHED));
                                        both.run();
                                    }

                                    @Override
                                    public void onError(int errorCode, String description) { both.run(); }
                                }, handler);
                    }

                    @Override
                    public void onError(int errorCode, String description) {
                        if (lookup != statusLookup || !isAdded() || getView() == null) return;
                        if (data == null) showMessage(getString(R.string.weather_error, description));
                    }
                }, handler);
    }

    private void showStatus(Status status, @Nullable String name, @Nullable String thumbnail,
                            @Nullable WeatherData data, @Nullable String updated) {
        boolean ok = status == Status.OK;
        // Out of the way at the bottom when all is well, first thing on the screen when something needs fixing
        ViewGroup parent = (ViewGroup) statusCard.getParent();
        parent.removeView(statusCard);
        parent.addView(statusCard, ok ? parent.getChildCount() : 0);
        statusCard.setVisibility(View.VISIBLE);

        if (status == Status.NO_PROVIDER) {
            statusProvider.setText(R.string.weather_status_no_provider_title);
            statusThumbnail.setVisibility(View.GONE);
        } else {
            statusProvider.setText(name);
            statusThumbnail.setVisibility(View.VISIBLE);
            int size = dp(36);
            HostManager hostManager = HostManager.getInstance(requireContext());
            // The previous provider's picture may still be on its way
            hostManager.getPicasso().cancelRequest(statusThumbnail);
            UIUtils.loadImageWithCharacterAvatar(requireContext(), hostManager, thumbnail, name, statusThumbnail,
                                                 size, size);
        }

        switch (status) {
            case OK:
                setOrHide(statusState, join(data.location, data.temperature, data.condition));
                break;
            case NO_PROVIDER:
                setOrHide(statusState, getString(R.string.weather_status_no_provider));
                break;
            default:
                setOrHide(statusState, getString(R.string.weather_status_not_fetched));
        }

        List<String> more = new ArrayList<>();
        if (ok && updated != null) more.add(getString(R.string.weather_updated, updated));
        // The add-on may name where its data comes from
        if (ok && data.provider != null && !data.provider.equals(name)) {
            more.add(getString(R.string.weather_provider, data.provider));
        }
        setOrHide(statusUpdated, more.isEmpty() ? null : TextUtils.join(" · ", more));

        statusAction.setText(ok ? R.string.weather_status_change : R.string.weather_status_fix);
    }

    private void addDetail(int label, String value) {
        if (value == null) return;
        LinearLayout line = new LinearLayout(requireContext());
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setPadding(0, dp(2), 0, dp(2));

        TextView l = new TextView(requireContext());
        applyTextAppearance(l, R.attr.textAppearanceBodyMedium);
        l.setTextColor(resolveColor(R.attr.colorOnSurfaceVariant));
        l.setText(label);
        line.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = new TextView(requireContext());
        applyTextAppearance(v, R.attr.textAppearanceBodyMedium);
        v.setText(value);
        v.setGravity(Gravity.END);
        line.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        details.addView(line);
    }

    private View divider() {
        View v = new View(requireContext());
        v.setBackgroundColor(resolveColor(R.attr.colorOutline));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.setMarginStart(dp(16));
        lp.setMarginEnd(dp(16));
        v.setLayoutParams(lp);
        return v;
    }

    private static void setOrHide(TextView view, String text) {
        view.setText(text);
        view.setVisibility(TextUtils.isEmpty(text) ? View.GONE : View.VISIBLE);
    }

    private static String join(String... parts) {
        List<String> present = new ArrayList<>();
        for (String p : parts) if (!TextUtils.isEmpty(p)) present.add(p);
        return present.isEmpty() ? null : TextUtils.join(" · ", present);
    }

    private static String lines(String... parts) {
        List<String> present = new ArrayList<>();
        for (String p : parts) if (!TextUtils.isEmpty(p)) present.add(p);
        return present.isEmpty() ? null : TextUtils.join("\n", present);
    }

    private void applyTextAppearance(TextView view, @AttrRes int attr) {
        TypedValue tv = new TypedValue();
        if (requireContext().getTheme().resolveAttribute(attr, tv, true) && tv.resourceId != 0)
            TextViewCompat.setTextAppearance(view, tv.resourceId);
    }

    private int resolveColor(@AttrRes int attr) {
        TypedValue tv = new TypedValue();
        if (!requireContext().getTheme().resolveAttribute(attr, tv, true)) return 0x40808080;
        return tv.resourceId != 0 ? requireContext().getColor(tv.resourceId) : tv.data;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }
}
