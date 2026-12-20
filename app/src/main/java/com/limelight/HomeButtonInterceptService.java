package com.limelight;

import android.accessibilityservice.AccessibilityService;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.input.KeyboardPacket;

/**
 * Accessibility service that, ONLY while a stream is active, swallows the controller's
 * Home/Guide button (KEYCODE_BUTTON_MODE / KEYCODE_HOME) before Android TV handles it,
 * and sends F12 (the default Steam screenshot key) to the host as a keyboard key instead.
 * When no stream is running every key is passed through untouched.
 */
public class HomeButtonInterceptService extends AccessibilityService {
    // Windows virtual key F12 (0x7B) with Moonlight's keyboard prefix (0x80)
    private static final short KEYMAP_F12 = (short) 0x807B;

    private static volatile NvConnection activeConnection;

    // Key codes whose ACTION_DOWN we consumed, so the matching ACTION_UP is consumed too
    private boolean modeDownConsumed;
    private boolean homeDownConsumed;

    /** Called by Game when the stream starts (conn != null) or ends (conn == null). */
    public static void setActiveConnection(NvConnection conn) {
        activeConnection = conn;
    }

    private static boolean isFromGameController(KeyEvent event) {
        InputDevice dev = event.getDevice();
        int sources = dev != null ? dev.getSources() : event.getSource();
        return (sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
               (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        boolean isMode = keyCode == KeyEvent.KEYCODE_BUTTON_MODE;
        // KEYCODE_HOME is only intercepted when it comes from a game controller,
        // so the TV remote's Home button always keeps working.
        boolean isHome = keyCode == KeyEvent.KEYCODE_HOME && isFromGameController(event);
        if (!isMode && !isHome) {
            return false;
        }

        NvConnection conn = activeConnection;

        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (conn == null) {
                return false;
            }
            if (event.getRepeatCount() == 0) {
                conn.sendKeyboardInput(KEYMAP_F12, KeyboardPacket.KEY_DOWN, (byte) 0, (byte) 0);
                if (isMode) modeDownConsumed = true; else homeDownConsumed = true;
            }
            return true;
        }
        else if (event.getAction() == KeyEvent.ACTION_UP) {
            boolean consumed = isMode ? modeDownConsumed : homeDownConsumed;
            if (!consumed) {
                return false;
            }
            if (isMode) modeDownConsumed = false; else homeDownConsumed = false;
            if (conn != null) {
                conn.sendKeyboardInput(KEYMAP_F12, KeyboardPacket.KEY_UP, (byte) 0, (byte) 0);
            }
            return true;
        }

        return conn != null;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }
}
