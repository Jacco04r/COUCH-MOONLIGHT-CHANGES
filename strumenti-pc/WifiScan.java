import java.lang.reflect.Method;
import java.util.Arrays;

/** Usage (adb shell): CLASSPATH=wifiscan.jar app_process / WifiScan status|off|on */
public class WifiScan {
    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "status";
        Object binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String.class).invoke(null, "wifi");
        Object wifi = Class.forName("android.net.wifi.IWifiManager$Stub")
                .getMethod("asInterface", Class.forName("android.os.IBinder")).invoke(null, binder);
        Method target = null;
        for (Method m : Class.forName("android.net.wifi.IWifiManager").getMethods()) {
            if (m.getName().equals("enableWifiConnectivityManager")) {
                target = m;
            }
        }
        System.out.println("method: " + target);
        if (target == null || !Arrays.equals(target.getParameterTypes(), new Class<?>[]{boolean.class})) {
            System.out.println("UNSUPPORTED");
            System.exit(2);
        }
        if (mode.equals("off") || mode.equals("on")) {
            target.invoke(wifi, mode.equals("on"));
            System.out.println("OK automatic Wi-Fi scan " + mode);
        }
        if (mode.equals("guard")) {
            guard(wifi, target);
        }
        System.exit(0);
    }

    /**
     * Keeps automatic scans off while connected. If the connection stays down for 20 s they are
     * enabled so that Android can reconnect to a saved network, then turned off again.
     */
    private static void guard(Object wifi, Method enable) throws Exception {
        // The abstract socket name works as a lock: only one guard can run at a time
        Object lock;
        try {
            lock = Class.forName("android.net.LocalServerSocket")
                    .getConstructor(String.class).newInstance("moonlight_f12_wifi_guard");
        } catch (java.lang.reflect.InvocationTargetException e) {
            System.out.println("GUARD already running");
            return;
        }
        Method getInfo = Class.forName("android.net.wifi.IWifiManager").getMethod("getConnectionInfo", String.class);
        Method getState = Class.forName("android.net.wifi.WifiInfo").getMethod("getSupplicantState");
        enable.invoke(wifi, false);
        System.out.println("GUARD started, scans off");
        System.out.flush();
        boolean scansOn = false;
        int downChecks = 0;
        while (lock != null) {
            Thread.sleep(10000);
            try {
                Object info = getInfo.invoke(wifi, "com.android.shell");
                boolean connected = info != null &&
                        "COMPLETED".equals(String.valueOf(getState.invoke(info)));
                if (connected) {
                    downChecks = 0;
                    if (scansOn) {
                        enable.invoke(wifi, false);
                        scansOn = false;
                    }
                } else if (++downChecks >= 2 && !scansOn) {
                    enable.invoke(wifi, true);
                    scansOn = true;
                }
            } catch (java.lang.reflect.InvocationTargetException e) {
                // The Wi-Fi service was restarted: exit, it starts again at the next stream
                return;
            }
        }
    }
}
