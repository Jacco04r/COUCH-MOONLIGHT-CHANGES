package com.limelight;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.input.KeyboardPacket;

/**
 * Accessibility service that, ONLY while a stream is active, takes over the controller's
 * Home/Guide button (KEYCODE_BUTTON_MODE / KEYCODE_HOME) before Android TV handles it:
 *
 *   Home (press and release)  -> F12 to the host (default Steam screenshot key)
 *   Home + Y                  -> go back to the Android TV home screen
 *   Home + X                  -> Shift+Tab to the host (Steam overlay)
 *
 * The F12 is sent when Home is released, and only if no combo was used while it was held.
 * Key filtering is requested from the system ONLY while a stream is running: with a key
 * filter installed Android routes every input event through an extra hop, so outside the
 * stream the service costs nothing and every key is passed through untouched.
 */
public class HomeButtonInterceptService extends AccessibilityService {
    // Windows virtual keys with Moonlight's keyboard prefix (0x80)
    private static final short KEYMAP_F12 = (short) 0x807B;
    private static final short KEYMAP_TAB = (short) 0x8009;
    private static final short KEYMAP_LSHIFT = (short) 0x80A0;

    private static final long KEY_TAP_MS = 60;

    private static volatile NvConnection activeConnection;
    private static volatile HomeButtonInterceptService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());

    // Home/Guide key currently held (the keycode whose ACTION_DOWN we consumed), or 0
    private int heldHomeKeyCode;
    private boolean comboUsed;
    // Combo buttons whose ACTION_DOWN we consumed, so their ACTION_UP is consumed too
    private boolean yDownConsumed;
    private boolean xDownConsumed;

    /** Called by Game when the stream starts (conn != null) or ends (conn == null). */
    public static void setActiveConnection(NvConnection conn) {
        activeConnection = conn;
        final HomeButtonInterceptService service = instance;
        if (service != null) {
            service.handler.post(service::updateKeyFiltering);
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        updateKeyFiltering();
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
        }
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // Must run on the main thread
    private void updateKeyFiltering() {
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) {
            return;
        }
        // Keep filtering while a Home press we consumed is still held, so its release is ours too
        boolean wanted = activeConnection != null || heldHomeKeyCode != 0;
        int flags = wanted ?
                info.flags | AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS :
                info.flags & ~AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        if (flags != info.flags) {
            info.flags = flags;
            setServiceInfo(info);
        }
    }

    /** Whether the user has enabled this service in the accessibility settings. */
    public static boolean isEnabled(Context context) {
        String enabled = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabled)) {
            return false;
        }
        ComponentName me = new ComponentName(context, HomeButtonInterceptService.class);
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabled);
        for (String s : splitter) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (me.equals(cn)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isFromGameController(KeyEvent event) {
        InputDevice dev = event.getDevice();
        int sources = dev != null ? dev.getSources() : event.getSource();
        return (sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
               (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    private void tapKey(final NvConnection conn, final short keyMap, final byte modifiers) {
        conn.sendKeyboardInput(keyMap, KeyboardPacket.KEY_DOWN, modifiers, (byte) 0);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                conn.sendKeyboardInput(keyMap, KeyboardPacket.KEY_UP, modifiers, (byte) 0);
            }
        }, KEY_TAP_MS);
    }

    private void sendShiftTab(final NvConnection conn) {
        conn.sendKeyboardInput(KEYMAP_LSHIFT, KeyboardPacket.KEY_DOWN, KeyboardPacket.MODIFIER_SHIFT, (byte) 0);
        conn.sendKeyboardInput(KEYMAP_TAB, KeyboardPacket.KEY_DOWN, KeyboardPacket.MODIFIER_SHIFT, (byte) 0);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                conn.sendKeyboardInput(KEYMAP_TAB, KeyboardPacket.KEY_UP, KeyboardPacket.MODIFIER_SHIFT, (byte) 0);
                conn.sendKeyboardInput(KEYMAP_LSHIFT, KeyboardPacket.KEY_UP, (byte) 0, (byte) 0);
            }
        }, KEY_TAP_MS);
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        int action = event.getAction();
        NvConnection conn = activeConnection;

        boolean isHomeKey = keyCode == KeyEvent.KEYCODE_BUTTON_MODE ||
                // KEYCODE_HOME is only taken over when it comes from a game controller,
                // so the TV remote's Home button always keeps working.
                (keyCode == KeyEvent.KEYCODE_HOME && isFromGameController(event));

        if (isHomeKey) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (heldHomeKeyCode == keyCode) {
                    // Auto-repeat of a press we already own
                    return true;
                }
                if (conn == null || heldHomeKeyCode != 0) {
                    return false;
                }
                heldHomeKeyCode = keyCode;
                comboUsed = false;
                return true;
            }
            else if (action == KeyEvent.ACTION_UP) {
                if (heldHomeKeyCode != keyCode) {
                    return false;
                }
                heldHomeKeyCode = 0;
                if (!comboUsed && conn != null) {
                    tapKey(conn, KEYMAP_F12, (byte) 0);
                }
                if (conn == null) {
                    // The stream ended while Home was held (e.g. Home+Y): stop filtering now
                    handler.post(this::updateKeyFiltering);
                }
                return true;
            }
            return heldHomeKeyCode == keyCode;
        }

        if (keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
            if (action == KeyEvent.ACTION_DOWN && heldHomeKeyCode != 0) {
                if (event.getRepeatCount() == 0) {
                    comboUsed = true;
                    yDownConsumed = true;
                    performGlobalAction(GLOBAL_ACTION_HOME);
                }
                return true;
            }
            else if (action == KeyEvent.ACTION_UP && yDownConsumed) {
                yDownConsumed = false;
                return true;
            }
            return false;
        }

        if (keyCode == KeyEvent.KEYCODE_BUTTON_X) {
            if (action == KeyEvent.ACTION_DOWN && heldHomeKeyCode != 0) {
                if (event.getRepeatCount() == 0) {
                    comboUsed = true;
                    xDownConsumed = true;
                    if (conn != null) {
                        sendShiftTab(conn);
                    }
                }
                return true;
            }
            else if (action == KeyEvent.ACTION_UP && xDownConsumed) {
                xDownConsumed = false;
                return true;
            }
            return false;
        }

        return false;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }
}
