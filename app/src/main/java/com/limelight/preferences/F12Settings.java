package com.limelight.preferences;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.widget.Toast;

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

    // Preset measured for the user's 2.4 GHz Wi-Fi link (45-70 Mbit/s real throughput,
    // 3 ms median ping with spikes up to ~55 ms). The bitrate leaves wide headroom for the
    // throughput dips, and "balanced" frame pacing absorbs Wi-Fi jitter instead of dropping
    // late frames (which shows up as stutter) at the cost of at most one frame of latency.
    private static final String PRESET_RESOLUTION = "1920x1080";
    private static final String PRESET_FPS = "60";
    private static final int PRESET_BITRATE_KBPS = 20000;
    private static final String PRESET_VIDEO_FORMAT = "auto"; // HEVC when the TV decoder supports it
    private static final String PRESET_FRAME_PACING = "balanced";

    // Bump to re-apply an updated preset once on the next launch
    private static final int PRESET_VERSION = 1;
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

    static void updateStatus(PreferenceFragment fragment) {
        Preference status = fragment.findPreference(KEY_STATUS);
        Activity activity = fragment.getActivity();
        if (status == null || activity == null) {
            return;
        }
        status.setSummary(HomeButtonInterceptService.isEnabled(activity) ?
                R.string.f12_status_on : R.string.f12_status_off);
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
