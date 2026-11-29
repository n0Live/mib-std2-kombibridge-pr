package de.aatokombi;

import de.vw.mib.asl.framework.api.dsiproxy.DSIProxy;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyDebugInterceptorAdapter;
import de.vw.mib.asl.framework.internal.framework.dsi.util.Utils;

/**
 * Diagnostics: every DSI KeyPanel call the HMI framework receives, at the point where it enters
 * the Java side, before any listener sees it.
 *
 * The MHI2 counterpart hooks de.esolutions.fw.dsi.keypanel.DSIKeyPanelDispatcher (zakklmv/MHI2-
 * CarPlay-AndroidAuto-VC-Maps, src/vcdiag). MIB2 STD2 has no such class: its DSI replies reach the
 * listeners through the framework's DSI skeleton (DSINotificationListenerInvokationHandler /
 * DSIResponseListenerInvocationHandler), which first calls every DSIProxyDebugInterceptor
 * registered with DSIProxy.addDebugInterceptor. A notification reaches the debug interceptors
 * BEFORE the skeleton drops it (invalid valid-flag, full dispatcher queue), so this sees more than
 * a listener does: any KeyPanel instance, any method (updateKey2, updateEncoder2, lastKey, ...),
 * also events no listener of ours would get. What the native key panel (J5) itself drops never
 * gets here.
 *
 * Read only: nothing is changed or consumed. Registered once, only at Config.Advanced.LOG_LEVEL
 * DEBUG or TRACE (from WheelKeys.attachOtherInstances). Log lines:
 *   "keytap n i<instance> <method> <args>"  notification (updates)
 *   "keytap r i<instance> <method> <args>"  response (replies to the unit's own requests)
 *   "keytap s i<instance> <ints> <args>"    a call from the HMI to the key panel service
 * The debug interceptors see every DSI service, so the type check comes first. Java 1.3 source;
 * never throws.
 */
public final class KeyPanelTap extends DSIProxyDebugInterceptorAdapter {
    /** Methods left out of the log: proximity and touch gestures come many times a second. */
    private static final String[] SKIPPED = {
        "updateProximity", "updateAdvancedProximity", "updateGesture2", "updateTouchSensitiveArea",
    };

    private static boolean attached;

    private final int listenerType;
    private final int serviceType;

    KeyPanelTap(int listenerType, int serviceType) {
        this.listenerType = listenerType;
        this.serviceType = serviceType;
    }

    /** Register the tap once; at INFO and above nothing is registered. Never throws. */
    public static void attach(DSIProxy proxy) {
        if (Config.Advanced.LOG_LEVEL > de.adi961.miblogger.MIBLogger.DEBUG || attached || proxy == null) {
            return;
        }
        try {
            int lt = Utils.getTypeIndex(org.dsi.ifc.keypanel.DSIKeyPanelListener.class);
            int st = Utils.getTypeIndex(org.dsi.ifc.keypanel.DSIKeyPanel.class);
            if (lt < 0) {
                ClusterVideo.log("keytap: no type index for DSIKeyPanelListener, not attached");
                return;
            }
            proxy.addDebugInterceptor(new KeyPanelTap(lt, st));
            attached = true;
            ClusterVideo.log("keytap: attached (listener type " + lt + ", service type " + st + ")");
        } catch (Throwable t) {
            ClusterVideo.log("keytap: " + t);
        }
    }

    public void invokeNotificationListener(int type, int instance, int method, Object[] args) {
        if (type == listenerType) listener("n", type, instance, method, args);
    }

    public void invokeResponseListener(int type, int instance, int method, Object[] args) {
        if (type == listenerType) listener("r", type, instance, method, args);
    }

    public void invokeService(int type, int a, int b, int c, Object[] args) {
        if (type != serviceType) return;
        try {
            ClusterVideo.log("keytap s i" + a + " " + b + " " + c + " " + args(args));
        } catch (Throwable t) {
            // diagnostics must never disturb the key panel
        }
    }

    private static void listener(String kind, int type, int instance, int method, Object[] args) {
        try {
            String name = Utils.getRuntimeListenerMethodName(type, method);
            if (skipped(name, args)) return;
            ClusterVideo.log(line(kind, instance, name, method, args));
        } catch (Throwable t) {
            // diagnostics must never disturb the key panel
        }
    }

    /** Left out of the log: the SKIPPED methods and key/encoder events of the touch keyboards. */
    static boolean skipped(String method, Object[] args) {
        if (method == null) return false;
        for (int i = 0; i < SKIPPED.length; i++) {
            if (SKIPPED[i].equals(method)) return true;
        }
        if (("updateKey2".equals(method) || "updateEncoder2".equals(method) || "updateKey".equals(method)
                || "updateEncoder".equals(method)) && args != null && args.length > 0
                && args[0] instanceof Integer) {
            return !WheelKeys.logged(((Integer) args[0]).intValue());
        }
        return false;
    }

    /** "keytap n i3 updateKey2 4 40 1 0 1"; an unknown method name shows as "#<index>". */
    static String line(String kind, int instance, String method, int index, Object[] args) {
        return "keytap " + kind + " i" + instance + " " + (method != null ? method : "#" + index) + " " + args(args);
    }

    static String args(Object[] args) {
        if (args == null) return "-";
        StringBuffer b = new StringBuffer(48);
        for (int i = 0; i < args.length; i++) {
            if (i > 0) b.append(' ');
            Object a = args[i];
            if (a instanceof Object[]) {
                Object[] o = (Object[]) a;
                b.append('[');
                for (int j = 0; j < o.length; j++) {
                    if (j > 0) b.append(',');
                    b.append(String.valueOf(o[j]));
                }
                b.append(']');
            } else if (a instanceof int[]) {
                int[] o = (int[]) a;
                b.append('[');
                for (int j = 0; j < o.length; j++) {
                    if (j > 0) b.append(',');
                    b.append(o[j]);
                }
                b.append(']');
            } else {
                b.append(String.valueOf(a));
            }
        }
        return b.toString();
    }
}
