/*
 * Copyright 2015 Synced Synapse. All rights reserved.
 *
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
package org.xbmc.kore.ui;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;

import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.google.android.material.color.DynamicColors;

import org.xbmc.kore.Settings;
import org.xbmc.kore.utils.UIUtils;
import org.xbmc.kore.utils.Utils;

/**
 * Base activity, where common behaviour is implemented
 */
public abstract class BaseActivity extends AppCompatActivity {

    private boolean defaultWindowInsetsApplied = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
//        StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
//                                           .detectDiskReads()
//                                           .detectDiskWrites()
//                                           .detectNetwork()   // or .detectAll() for all detectable problems
//                                           .penaltyLog()
//                                           .build());
//        StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
//                                       .detectLeakedSqlLiteObjects()
//                                       .detectLeakedClosableObjects()
//                                       .penaltyLog()
//                                       .penaltyDeath()
//                                       .build());

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);

        String themeColor = prefs.getString(Settings.KEY_PREF_THEME_COLOR, Settings.DEFAULT_PREF_THEME_COLOR),
                themeVariant = prefs.getString(Settings.KEY_PREF_THEME_VARIANT, Settings.DEFAULT_PREF_THEME_VARIANT);
        setTheme(Settings.getThemeResourceId(themeColor, themeVariant));
        if (Utils.isSOrLater() && themeColor.equals(Settings.THEME_COLOR_SYSTEM)) {
            DynamicColors.applyToActivityIfAvailable(this);
        }

        String preferredLocale = prefs.getString(Settings.KEY_PREF_SELECTED_LANGUAGE, null);
        if (!TextUtils.isEmpty(preferredLocale))
            Utils.setLocale(this, preferredLocale);

        super.onCreate(savedInstanceState);
        // Draw every activity edge-to-edge, behind transparent system bars
        UIUtils.setupEdgeToEdge(this);
    }

    /**
     * Applies the default system bar insets to the standard layouts once the content view is set.
     * See {@link UIUtils#applyDefaultWindowInsets(android.app.Activity)} and {@link #handlesWindowInsets()}
     */
    @Override
    public void onContentChanged() {
        super.onContentChanged();
        if (!handlesWindowInsets() && !defaultWindowInsetsApplied) {
            defaultWindowInsetsApplied = UIUtils.applyDefaultWindowInsets(this);
        }
    }

    /**
     * Subclasses that apply window insets to their own layout (e.g. the remote) should return true, so that
     * the default inset handling doesn't apply them twice
     * @return Whether this activity handles window insets itself
     */
    protected boolean handlesWindowInsets() {
        return false;
    }
}
