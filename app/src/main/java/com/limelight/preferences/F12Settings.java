package com.limelight.preferences;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Map;

import com.limelight.HomeButtonInterceptService;
import com.limelight.R;

/**
 * "Moonlight F12" section of the settings: controller commands, status of the
 * Home button accessibility service and a streaming preset tuned for the user's network.
 */
public class F12Settings {
    static final String KEY_STATUS = "f12_service_status";
    static final String KEY_COMMANDS = "f12_controller_commands";
    static final String KEY_PRESET = "f12_preset_network";

    // Preset measured on the user's network (TV on 2.4 GHz Wi-Fi): a UDP test that mimics the
    // stream (90 frames/s, bursts of 1200-byte packets) showed no loss up to 35 Mbps and loss
    // starting around 40 Mbps. During real play the link still has short stalls (up to ~150 ms)
    // that no bitrate avoids, so the preset uses 60 FPS (the panel's refresh rate) at 15 Mbps,
    // with "balanced" pacing to absorb jitter.
    private static final String PRESET_RESOLUTION = "1920x1080";
    private static final String PRESET_FPS = "60";
    private static final int PRESET_BITRATE_KBPS = 15000;
    private static final String PRESET_VIDEO_FORMAT = "auto"; // HEVC when the TV decoder supports it
    private static final String PRESET_FRAME_PACING = "balanced";

    // Bump to re-apply an updated preset once on the next launch
    private static final int PRESET_VERSION = 3;
    private static final String PRESET_VERSION_KEY = "f12_preset_applied_version";

    static void setup(final PreferenceFragment fragment) {
        Preference status = fragment.findPreference(KEY_STATUS);
        if (status != null) {
            status.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    try {
                        fragment.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(fragment.getActivity(), R.string.f12_no_accessibility_settings,
                                Toast.LENGTH_LONG).show();
                    }
                    return true;
                }
            });
        }

        Preference commands = fragment.findPreference(KEY_COMMANDS);
        if (commands != null) {
            commands.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    new AlertDialog.Builder(fragment.getActivity())
                            .setTitle(R.string.f12_commands_title)
                            .setMessage(R.string.f12_commands_text)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                    return true;
                }
            });
        }

        Preference preset = fragment.findPreference(KEY_PRESET);
        if (preset != null) {
            preset.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    new AlertDialog.Builder(fragment.getActivity())
                            .setTitle(R.string.f12_preset_title)
                            .setMessage(R.string.f12_preset_confirm)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(android.R.string.ok, (dialog, which) -> applyPreset(fragment))
                            .show();
                    return true;
                }
            });
        }

        updateStatus(fragment);
    }

    // Preferences whose current value is shown on top of their description
    private static final String[] VALUE_SUMMARY_KEYS = {
            PreferenceConfiguration.RESOLUTION_PREF_STRING,
            PreferenceConfiguration.FPS_PREF_STRING,
            PreferenceConfiguration.BITRATE_PREF_STRING,
            "frame_pacing",
            "video_format",
            "list_audio_config",
    };

    /**
     * Shows "Attuale: <value>" above the description of the main settings and keeps it in
     * sync while the screen is open. Register the returned listener in onResume and
     * unregister it in onPause.
     */
    static SharedPreferences.OnSharedPreferenceChangeListener createValueSummaries(final PreferenceFragment fragment) {
        final Map<String, CharSequence> descriptions = new HashMap<>();
        for (String key : VALUE_SUMMARY_KEYS) {
            Preference pref = fragment.findPreference(key);
            if (pref != null) {
                CharSequence d = pref.getSummary();
                descriptions.put(key, d != null ? d.toString().replace("%", "%%") : "");
            }
        }
        SharedPreferences.OnSharedPreferenceChangeListener listener = (prefs, key) -> {
            if (descriptions.containsKey(key)) {
                refreshValueSummary(fragment, prefs, key, descriptions.get(key));
            }
            if (KEY_STATUS.equals(key)) {
                updateStatus(fragment);
            }
        };
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(fragment.getActivity());
        for (Map.Entry<String, CharSequence> e : descriptions.entrySet()) {
            refreshValueSummary(fragment, prefs, e.getKey(), e.getValue());
        }
        return listener;
    }

    private static void refreshValueSummary(PreferenceFragment fragment, SharedPreferences prefs,
                                            String key, CharSequence description) {
        Preference pref = fragment.findPreference(key);
        if (pref == null) {
            return;
        }
        String value = null;
        if (PreferenceConfiguration.BITRATE_PREF_STRING.equals(key)) {
            int kbps = prefs.getInt(key, PreferenceConfiguration.getDefaultBitrate(fragment.getActivity()));
            value = (kbps % 1000 == 0 ? String.valueOf(kbps / 1000) : String.valueOf(kbps / 1000f)) + " Mbps";
        }
        else if (pref instanceof ListPreference) {
            ListPreference list = (ListPreference) pref;
            String stored = prefs.getString(key, list.getValue());
            int idx = stored != null ? list.findIndexOfValue(stored) : -1;
            CharSequence[] entries = list.getEntries();
            if (idx >= 0 && entries != null && idx < entries.length) {
                value = entries[idx].toString();
            }
            else if (stored != null) {
                value = stored;
            }
        }
        if (value == null) {
            return;
        }
        String text = "Attuale: " + value + (description.length() > 0 ? "\n" + description : "");
        // ListPreference formats its summary with String.format()
        pref.setSummary(pref instanceof ListPreference ? text : text.replace("%%", "%"));
    }

    /** Short description of the active streaming settings, e.g. "1080p · 60 FPS · 15 Mbps". */
    public static String describeStream(Context context) {
        PreferenceConfiguration config = PreferenceConfiguration.readPreferences(context);
        String mbps = config.bitrate % 1000 == 0 ?
                String.valueOf(config.bitrate / 1000) : String.valueOf(config.bitrate / 1000f);
        return config.height + "p · " + config.fps + " FPS · " + mbps + " Mbps";
    }

    static void updateStatus(PreferenceFragment fragment) {
        Preference status = fragment.findPreference(KEY_STATUS);
        Activity activity = fragment.getActivity();
        if (status == null || activity == null) {
            return;
        }
        boolean on = HomeButtonInterceptService.isEnabled(activity);
        status.setSummary(on ? R.string.f12_status_on : R.string.f12_status_off);
        status.setIcon(on ? R.drawable.ic_pref_check : R.drawable.ic_pref_warning);
    }

    /** Applies the network preset once per PRESET_VERSION (called at app start). */
    public static void applyPresetOnce(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        if (prefs.getInt(PRESET_VERSION_KEY, 0) >= PRESET_VERSION) {
            return;
        }
        writePreset(prefs);
        Toast.makeText(context, R.string.f12_preset_auto_applied, Toast.LENGTH_LONG).show();
    }

    private static void writePreset(SharedPreferences prefs) {
        prefs.edit()
                .putString(PreferenceConfiguration.RESOLUTION_PREF_STRING, PRESET_RESOLUTION)
                .putString(PreferenceConfiguration.FPS_PREF_STRING, PRESET_FPS)
                // The TV panel is 60 Hz: without this the settings screen drops the 90 FPS
                // option for users who want to select it manually
                .putBoolean(PreferenceConfiguration.UNLOCK_FPS_STRING, true)
                .putInt(PreferenceConfiguration.BITRATE_PREF_STRING, PRESET_BITRATE_KBPS)
                .putString("video_format", PRESET_VIDEO_FORMAT)
                .putString("frame_pacing", PRESET_FRAME_PACING)
                .putInt(PRESET_VERSION_KEY, PRESET_VERSION)
                .commit();
    }

    private static void applyPreset(PreferenceFragment fragment) {
        Activity activity = fragment.getActivity();
        if (activity == null) {
            return;
        }
        writePreset(PreferenceManager.getDefaultSharedPreferences(activity));
        Toast.makeText(activity, R.string.f12_preset_applied, Toast.LENGTH_LONG).show();
        if (activity instanceof StreamSettings) {
            ((StreamSettings) activity).reloadSettings();
        }
    }
}
