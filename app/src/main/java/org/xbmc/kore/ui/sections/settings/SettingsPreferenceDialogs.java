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
package org.xbmc.kore.ui.sections.settings;

import android.app.Dialog;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.DialogPreference;
import androidx.preference.ListPreferenceDialogFragmentCompat;
import androidx.preference.MultiSelectListPreferenceDialogFragmentCompat;
import androidx.preference.PreferenceDialogFragmentCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * List and multi-select list preference dialogs shown as Material 3 dialogs.
 * They behave exactly like the androidx.preference ones; only the dialog builder changes
 * ({@link MaterialAlertDialogBuilder} instead of the AppCompat AlertDialog.Builder).
 */
public final class SettingsPreferenceDialogs {

    private SettingsPreferenceDialogs() { }

    /**
     * Same setup as {@link PreferenceDialogFragmentCompat#onCreateDialog(Bundle)}, with a Material builder.
     * The dialog fragment is the button listener, so that it tracks which button closed the dialog.
     */
    static MaterialAlertDialogBuilder createBuilder(PreferenceDialogFragmentCompat fragment) {
        DialogPreference preference = fragment.getPreference();
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(fragment.requireContext());
        builder.setTitle(preference.getDialogTitle())
               .setIcon(preference.getDialogIcon())
               .setPositiveButton(preference.getPositiveButtonText(), fragment)
               .setNegativeButton(preference.getNegativeButtonText(), fragment);
        if (preference.getDialogMessage() != null) {
            builder.setMessage(preference.getDialogMessage());
        }
        return builder;
    }

    public static class ListDialog extends ListPreferenceDialogFragmentCompat {
        public static ListDialog newInstance(String key) {
            ListDialog fragment = new ListDialog();
            Bundle args = new Bundle(1);
            args.putString(ARG_KEY, key);
            fragment.setArguments(args);
            return fragment;
        }

        @NonNull
        @Override
        public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
            MaterialAlertDialogBuilder builder = createBuilder(this);
            onPrepareDialogBuilder(builder);
            return builder.create();
        }
    }

    public static class MultiSelectListDialog extends MultiSelectListPreferenceDialogFragmentCompat {
        public static MultiSelectListDialog newInstance(String key) {
            MultiSelectListDialog fragment = new MultiSelectListDialog();
            Bundle args = new Bundle(1);
            args.putString(ARG_KEY, key);
            fragment.setArguments(args);
            return fragment;
        }

        @NonNull
        @Override
        public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
            MaterialAlertDialogBuilder builder = createBuilder(this);
            onPrepareDialogBuilder(builder);
            return builder.create();
        }
    }
}
