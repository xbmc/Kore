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
package org.xbmc.kore.ui.generic;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import org.xbmc.kore.R;
import org.xbmc.kore.databinding.DialogSendTextBinding;
import org.xbmc.kore.jsonrpc.ApiCallback;
import org.xbmc.kore.utils.UIUtils;

/**
 * Dialog that allows the user to send text.
 * When Kodi asks for input, the dialog starts with Kodi's current value and fits the kind of input
 * (masked password with a show/hide toggle, number, IP address, date, time). Text input gets no suggestions,
 * autocorrect, auto-capitals or learning, so tokens and URLs go out as typed; leading/trailing spaces are trimmed.
 * The text is never logged or kept: the field doesn't save its state, and Kodi's value isn't put in the arguments.
 */
public class SendTextDialogFragment extends DialogFragment {
    private static final String TITLE_KEY = "TITLE";
    private static final String TYPE_KEY = "TYPE";
    /** Fragment tag, so the dialog can be found (and closed when Kodi closes its keyboard) */
    public static final String TAG = "kore_send_text";

    // Kodi's input types (Input.OnInputRequested "type")
    public static final String TYPE_KEYBOARD = "keyboard";
    public static final String TYPE_PASSWORD = "password";
    public static final String TYPE_NUMERIC_PASSWORD = "numericpassword";
    public static final String TYPE_NUMBER = "number";
    public static final String TYPE_IP = "ip";
    public static final String TYPE_DATE = "date";
    public static final String TYPE_TIME = "time";
    public static final String TYPE_SECONDS = "seconds";

    // The listener activity we will call when the user finishes the selection
    private SendTextDialogListener mListener;

    /** Kodi's current value; deliberately not in the arguments, which are saved (it may be a password) */
    @Nullable private String initialValue;

    /**
     * Interface to pass events back to the calling activity
     * The calling activity must implement this interface
     */
    public interface SendTextDialogListener {
        void onSendTextFinished(String text, boolean done);
        void onSendTextCancel();
    }

    private DialogSendTextBinding binding;

    /**
     * Create a new instance of the dialog, providing arguments.
     * @param title
     *        Title of the dialog
     * @return
     *        New dialog
     */
    public static SendTextDialogFragment newInstance(String title) {
        return newInstance(title, null, null);
    }

    /**
     * A dialog for Kodi's input request
     * @param title Kodi's title for it (may be null, then "Send text")
     * @param type Kodi's input type (TYPE_*), null for plain text
     * @param value Kodi's current value, pre-filled with the cursor at the end
     */
    public static SendTextDialogFragment newInstance(@Nullable String title, @Nullable String type,
                                                     @Nullable String value) {
        SendTextDialogFragment dialog = new SendTextDialogFragment();

        Bundle args = new Bundle();
        args.putString(TITLE_KEY, title);
        args.putString(TYPE_KEY, type);
        dialog.setArguments(args);
        dialog.initialValue = value;
        return dialog;
    }

    /**
     * Shows the dialog, replacing one that's already open (a new request from Kodi supersedes the old one)
     * @return Whether it could be shown (not after the activity saved its state)
     */
    public boolean showReplacing(FragmentManager fragmentManager) {
        if (fragmentManager.isStateSaved()) return false;
        dismissIfShown(fragmentManager);
        // Right away, so a request to close it that's already waiting finds it
        showNow(fragmentManager, TAG);
        return true;
    }

    /**
     * Closes the dialog if it's open, e.g. because Kodi's keyboard closed on the TV
     * @return Whether it was still showing (not already closed by sending or cancelling)
     */
    public static boolean dismissIfShown(FragmentManager fragmentManager) {
        DialogFragment shown = (DialogFragment) fragmentManager.findFragmentByTag(TAG);
        if (shown == null) return false;
        Dialog dialog = shown.getDialog();
        boolean showing = dialog != null && dialog.isShowing();
        shown.dismissAllowingStateLoss();
        return showing;
    }

    /**
     * Callback for Input.SendText that shows what Kodi answered, since the TV may be out of sight.
     * Only the number of characters is shown, never the text.
     */
    public static ApiCallback<String> reportResult(final View anchor, final int characters) {
        return new ApiCallback<String>() {
            @Override
            public void onSuccess(String result) {
                UIUtils.showSnackbar(anchor, anchor.getResources().getQuantityString(
                        R.plurals.send_text_sent, characters, characters, result == null ? "OK" : result));
            }

            @Override
            public void onError(int errorCode, String description) {
                UIUtils.showSnackbar(anchor, anchor.getContext().getString(R.string.send_text_error, description));
            }
        };
    }

    /**
     * Override the attach to the activity to guarantee that the activity implements required interface
     *
     * @param context Context activity that implements listener interface
     */
    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        try {
            mListener = (SendTextDialogListener)context;
        } catch (ClassCastException e) {
            throw new ClassCastException(context + " must implement SendTextDialogListener");
        }
    }

    /**
     * Create the dialog
     * @param savedInstanceState Saved state
     * @return Created dialog
     */
    @NonNull
    @Override
    @SuppressWarnings("InflateParams")
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());

        assert getArguments() != null;
        String title = getArguments().getString(TITLE_KEY);
        if (title == null || title.trim().isEmpty()) title = getString(R.string.send_text);
        final String type = getArguments().getString(TYPE_KEY);
        binding = DialogSendTextBinding.inflate(requireActivity().getLayoutInflater(), null, false);
        setUpInput(type);
        if (initialValue != null) {
            binding.textToSend.setText(initialValue);
            binding.textToSend.setSelection(binding.textToSend.length());
        }
        binding.paste.setOnClickListener(v -> paste());

        builder.setTitle(title)
               .setView(binding.getRoot())
               .setPositiveButton(R.string.send, (dialog, which) -> {
                   if (binding.textToSend.getText() != null)
                       mListener.onSendTextFinished(textToSend(), binding.finishAfterSend.isChecked());
               })
               .setNegativeButton(android.R.string.cancel, (dialog, which) -> mListener.onSendTextCancel());

        final Dialog dialog = builder.create();
        binding.textToSend.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
        });
        binding.textToSend.requestFocus();
        binding.textToSend.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND ) {
                    onSendTextFinished();
                }  // handles enter key on external keyboard, issue #99
                else if (actionId == EditorInfo.IME_ACTION_UNSPECIFIED &&
                        (event != null && event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    onSendTextFinished();
                }
                dialog.dismiss();
                return false;
            }

            private void onSendTextFinished() {
                if (binding.textToSend.getText() != null)
                    mListener.onSendTextFinished(textToSend(), binding.finishAfterSend.isChecked());}
        });
        return dialog;
    }

    /** The text as it goes to Kodi: without leading and trailing spaces (inner ones stay) */
    private String textToSend() {
        Editable text = binding.textToSend.getText();
        return text == null ? "" : text.toString().trim();
    }

    /** Keyboard, masking and accepted characters for Kodi's kind of input */
    private void setUpInput(@Nullable String type) {
        // No suggestions, autocorrect, auto-capitals (none of the CAP flags) or learning from what's typed
        int noLearning = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
        binding.textToSend.setImeOptions(EditorInfo.IME_ACTION_SEND | noLearning);
        TextInputLayout layout = binding.textToSendLayout;
        if (type == null) type = TYPE_KEYBOARD;
        switch (type) {
            case TYPE_PASSWORD:
                binding.textToSend.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD |
                                                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
                break;
            case TYPE_NUMERIC_PASSWORD:
                binding.textToSend.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
                layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
                break;
            case TYPE_NUMBER:
                binding.textToSend.setInputType(InputType.TYPE_CLASS_NUMBER);
                break;
            case TYPE_IP:
                // A number pad with a dot; several dots allowed
                acceptOnly("0123456789.", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                break;
            case TYPE_DATE:
                acceptOnly("0123456789/.-", InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
                break;
            case TYPE_TIME:
            case TYPE_SECONDS:
                acceptOnly("0123456789:", InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_TIME);
                break;
            default:
                binding.textToSend.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        }
    }

    private void acceptOnly(String characters, int keyboard) {
        binding.textToSend.setKeyListener(DigitsKeyListener.getInstance(characters));
        // The key listener picks a text keyboard for these characters, ask for the number/date/time pad instead
        binding.textToSend.setRawInputType(keyboard);
    }

    /** Pastes the clipboard's text at the cursor (over the selection) */
    private void paste() {
        ClipboardManager clipboard = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = clipboard != null ? clipboard.getPrimaryClip() : null;
        if (clip == null || clip.getItemCount() == 0) return;
        CharSequence pasted = clip.getItemAt(0).coerceToText(requireContext());
        if (pasted == null || pasted.length() == 0) return;
        Editable text = binding.textToSend.getText();
        if (text == null) return;
        int start = Math.max(0, Math.min(binding.textToSend.getSelectionStart(), binding.textToSend.getSelectionEnd()));
        int end = Math.max(0, Math.max(binding.textToSend.getSelectionStart(), binding.textToSend.getSelectionEnd()));
        text.replace(start, end, pasted);
    }
}
