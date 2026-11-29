package de.aatokombi;

import de.adi961.miblogger.MIBLogger;

/**
 * Host test of the small decisions in de.aatokombi that need no head unit: the cluster video state
 * line (ClusterVideo.parseState), the steering-wheel key handling (WheelKeys) and the IPC end line
 * (IpcFile). In this package to reach the package-private members. Run by tests/jar/run.sh; never part of the shipped jar.
 */
public final class ModStateTest {
    private static int failed;

    private static void eq(String what, String got, String want) {
        if (got == null ? want != null : !got.equals(want)) {
            failed++;
            System.out.println("  FAIL " + what + ": got " + got + ", want " + want);
        }
    }

    private static void ok(String what, boolean cond) {
        if (!cond) {
            failed++;
            System.out.println("  FAIL " + what);
        }
    }

    private static String join(String[] s) {
        return s == null ? null : s[0] + "|" + s[1] + "|" + s[2];
    }

    private static void stateLine() {
        eq("video on, session open", join(ClusterVideo.parseState("1 1 57 1\n")), "1|57|1");
        eq("stream started, DisplayManager not yet", join(ClusterVideo.parseState("1 0 58 1\n")), "0|58|1");
        eq("session open, no video", join(ClusterVideo.parseState("0 0 59 1\n")), "0|59|1");
        eq("session closed", join(ClusterVideo.parseState("0 0 60 0\n")), "0|60|0");
        eq("older libgal without the session field: follows video", join(ClusterVideo.parseState("1 1 61\n")), "1|61|1");
        eq("older libgal, no video", join(ClusterVideo.parseState("0 0 62\n")), "0|62|0");
        // What a read gives while the libgal rewrites the file: nothing, or a cut line. Not a state.
        eq("no file", join(ClusterVideo.parseState(null)), null);
        eq("empty file", join(ClusterVideo.parseState("")), null);
        eq("only whitespace", join(ClusterVideo.parseState("\n")), null);
        eq("cut after the flags", join(ClusterVideo.parseState("1 1")), null);
        eq("cut before the tick", join(ClusterVideo.parseState("1 1 ")), null);
        eq("garbage", join(ClusterVideo.parseState("xxxxxxx")), null);
    }

    private static void viewKey() {
        ok("patch installed and on -> the View code", WheelKeys.viewCodeFor(true, false) == 59);
        ok("patch installed but switched off -> stock key", WheelKeys.viewCodeFor(true, true) == -1);
        ok("no patch -> stock key", WheelKeys.viewCodeFor(false, false) == -1);
        ok("no patch, off file left over -> stock key", WheelKeys.viewCodeFor(false, true) == -1);

        // state 1 = pressed (a release would write /dev/shmem/aa_view_key)
        WheelKeys.viewCode = -1;
        ok("no patch: code 59 on the wheel goes to the stock handling", !WheelKeys.key(WheelKeys.KEYBOARD_MFW, 59, 1, 0, 0));
        WheelKeys.viewCode = 59;
        ok("patch: code 59 on the wheel is ours", WheelKeys.key(WheelKeys.KEYBOARD_MFW, 59, 1, 0, 0));
        ok("patch: also on the 3GP wheel keyboard", WheelKeys.key(WheelKeys.KEYBOARD_MFW_3GP, 59, 1, 0, 0));
        ok("patch: code 59 on another keyboard is not", !WheelKeys.key(2, 59, 1, 0, 0));
        ok("patch: another code on the wheel is not", !WheelKeys.key(WheelKeys.KEYBOARD_MFW, 58, 1, 0, 0));
        WheelKeys.viewCode = -1;
    }

    /** The menu of keys that can step the mode: codes, and OK (no key, seen indirectly). */
    private static void modeKeyChoices() {
        ok("NONE has no code", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.NONE) == -1);
        ok("volume roller", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.VOLUME_ROLLER) == 44);
        ok("back", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.BACK) == 41);
        ok("voice", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.VOICE) == 50);
        ok("next", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.NEXT) == 46);
        ok("previous", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.PREVIOUS) == 47);
        ok("up", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.UP) == 38);
        ok("down", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.DOWN) == 39);
        ok("menu right", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.MENU_RIGHT) == 36);
        ok("menu left", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.MENU_LEFT) == 37);
        ok("OK has no key code", WheelKeys.modeKeyCode(Config.ClusterMap.ModeKey.OK) == -1);
        ok("an unknown choice has none", WheelKeys.modeKeyCode(99) == -1);
        int[] all = {1, 2, 3, 4, 5, 6, 7, 8, 9};
        boolean unique = true;
        for (int i = 0; i < all.length; i++) {
            for (int j = i + 1; j < all.length; j++) {
                if (WheelKeys.modeKeyCode(all[i]) == WheelKeys.modeKeyCode(all[j])) unique = false;
            }
        }
        ok("every choice has its own code", unique);
        // the indirect OK: without ModeKey.OK chosen it only logs
        WheelKeys.takeCycleRequest();
        boolean okChosen = Config.ClusterMap.MODE_KEY == Config.ClusterMap.ModeKey.OK && Config.ClusterMap.MODE_CYCLE;
        ok("OK seen with the AA map: handled only when OK is the mode key", WheelKeys.okSeen("test", true, false) == okChosen);
        ok("OK seen with the AA map: a cycle only when OK is the mode key", WheelKeys.takeCycleRequest() == okChosen);
        ok("OK seen with the unit's map: always passed on", !WheelKeys.okSeen("test", false, true));
        ok("... a cycle only when OK is the mode key", WheelKeys.takeCycleRequest() == okChosen);
        ok("OK seen without a map: never handled", !WheelKeys.okSeen("test", false, false));
        ok("... and no cycle", !WheelKeys.takeCycleRequest());
    }

    /** Insets templates: names, the table install rule, the build's table. */
    private static void insetsTemplates() {
        ok("template words", ClusterInsets.parse("hide") == 0 && ClusterInsets.parse("narrow") == 1
                && ClusterInsets.parse("medium\n") == 2 && ClusterInsets.parse(" wide ") == 3);
        ok("unknown template word", ClusterInsets.parse("huge") == -1 && ClusterInsets.parse(null) == -1);
        ok("names", "hide".equals(ClusterInsets.name(0)) && "wide".equals(ClusterInsets.name(3)));
        ok("scales", ClusterInsets.scale(ClusterInsets.HIDE) == 0 && ClusterInsets.scale(ClusterInsets.NARROW) == 500
                && ClusterInsets.scale(ClusterInsets.MEDIUM) == 1000 && ClusterInsets.scale(ClusterInsets.WIDE) == 2000);
        String b = AppInsetsDefault.TEXT;
        ok("the build's table starts with the header", b.startsWith(ClusterInsets.HEADER));
        ok("the build's table has a default line per template", b.indexOf("default hide") >= 0 && b.indexOf("default narrow") >= 0
                && b.indexOf("default medium") >= 0 && b.indexOf("default wide") >= 0);
        ok("no table on the unit: install", ClusterInsets.replaceTable(null, b));
        ok("the same default: nothing to write", !ClusterInsets.replaceTable(b, b));
        ok("an older default: replaced", ClusterInsets.replaceTable(ClusterInsets.HEADER + " old\nx 1 2 3 4\n", b));
        ok("a table without the header: kept", !ClusterInsets.replaceTable("google 1 2 3 4\n", b));
        int t = ClusterInsets.current();
        ok("the first template is the configured one", t == Config.ClusterMap.INSETS_TEMPLATE);
        ClusterInsets.set(ClusterInsets.NARROW);
        ClusterInsets.step(-1);
        ok("narrower than narrow: hide", ClusterInsets.current() == ClusterInsets.HIDE);
        ClusterInsets.step(-1);
        ok("narrower than hide: stays", ClusterInsets.current() == ClusterInsets.HIDE);
        ClusterInsets.step(1);
        ClusterInsets.step(1);
        ok("two wider: medium", ClusterInsets.current() == ClusterInsets.MEDIUM);
        ClusterInsets.step(1);
        ClusterInsets.step(1);
        ok("wider than wide: stays", ClusterInsets.current() == ClusterInsets.WIDE);
        ClusterInsets.next();
        ok("next after wide: hide", ClusterInsets.current() == ClusterInsets.HIDE);
        ok("save: a new template is written", ClusterInsets.needsSave(ClusterInsets.WIDE, ClusterInsets.NARROW));
        ok("save: nothing saved yet", ClusterInsets.needsSave(ClusterInsets.NARROW, -1));
        ok("save: the same as saved: no write", !ClusterInsets.needsSave(ClusterInsets.MEDIUM, ClusterInsets.MEDIUM));
        ok("save: no template: no write", !ClusterInsets.needsSave(-1, ClusterInsets.MEDIUM));
    }

    /** The GEM menu's settings: the file format, the keys, the probe lines. */
    private static void gemSettings() {
        ok("the mode key is a GEM key", Settings.owns(9002) && Settings.owns(9012) && Settings.owns(9101));
        ok("a stock HMI key is not ours", !Settings.owns(401) && !Settings.owns(10));
        ok("defaults: the mode key reads as Config's", Settings.readInt(9002) == Config.ClusterMap.MODE_KEY);
        int[] v = new int[30];
        int n = Settings.parseInto("# c\nClusterMap.MODE_KEY=10\nbad line\nManeuverStages.NEAR_METERS = 300\nX.Y=1\nClusterMap.DPI=x\n", v);
        ok("two lines parsed", n == 2);
        int[] d = new int[30];
        String f = Settings.format(d, d);
        ok("nothing changed: only the header", f.indexOf('=') < 0);
        ok("probe value", "140".equals(Settings.probeValue("a=1 live_t=140 live_b=265", "live_t")));
        ok("probe value at the start", "1".equals(Settings.probeValue("a=1 live_t=140", "a")));
        ok("probe value absent", "-".equals(Settings.probeValue("a=1", "b")) && "-".equals(Settings.probeValue(null, "b")));
        ok("a status line never throws", Settings.readString(9104) != null && Settings.readString(9999) != null);
        // every key of the GEM screens is one of ours
        String esd = Settings.read("gem/aatokombi.esd");
        ok("the GEM screens are there", esd != null && esd.indexOf("screen AAtoKombi Main") >= 0);
        boolean all = esd != null;
        int keys = 0, p = 0;
        while (esd != null && (p = esd.indexOf("hmi 0x01be00df ", p)) >= 0) {
            p += 15;
            int e = p;
            while (e < esd.length() && esd.charAt(e) >= '0' && esd.charAt(e) <= '9') e++;
            int k = Integer.parseInt(esd.substring(p, e));
            keys++;
            if (!Settings.owns(k)) { all = false; System.out.println("    not a Settings key: " + k); }
        }
        ok("every GEM key (" + keys + ") is a Settings key", all && keys > 20);
    }

    private static void modeKey() {
        modeKeyChoices();
        int key = WheelKeys.modeKeyCode(Config.ClusterMap.MODE_KEY);
        if (key < 0 || !Config.ClusterMap.MODE_CYCLE) {
            ok("no mode key configured: nothing requested", !WheelKeys.takeCycleRequest());
            return;
        }
        WheelKeys.takeCycleRequest();
        ok("the mode key never hides the key from the stock handling", !WheelKeys.key(WheelKeys.KEYBOARD_MFW, key, 1, 0, 0));
        ok("pressed: nothing yet", !WheelKeys.takeCycleRequest());
        WheelKeys.key(WheelKeys.KEYBOARD_MFW, key, 3, 0, 0);
        ok("held ~0.8 s: nothing yet", !WheelKeys.takeCycleRequest());
        WheelKeys.key(WheelKeys.KEYBOARD_MFW, key, 4, 0, 0);
        ok("held ~2 s: next mode requested", WheelKeys.takeCycleRequest());
        ok("the request is taken once", !WheelKeys.takeCycleRequest());
        WheelKeys.key(WheelKeys.KEYBOARD_MFW, key, 5, 0, 0);
        ok("still held: not requested again", !WheelKeys.takeCycleRequest());
        WheelKeys.key(WheelKeys.KEYBOARD_MFW, key, 0, 0, 0);
        WheelKeys.key(WheelKeys.KEYBOARD_MFW, key, 1, 0, 0);
        WheelKeys.key(WheelKeys.KEYBOARD_MFW, key, 4, 0, 0);
        ok("released and held again: requested again", WheelKeys.takeCycleRequest());
        WheelKeys.key(2, key, 4, 0, 0);
        ok("the same code on another keyboard: nothing", !WheelKeys.takeCycleRequest());
    }

    private static void quiet() {
        String where = "ModStateTest#1";
        ok("a place never noted counts 0", Quiet.count(where, false) == 0);
        for (int i = 1; i <= 7; i++) Quiet.note(where, new RuntimeException("x" + i));
        ok("every swallowed exception is counted", Quiet.count(where, false) == 7);
        ok("another place has its own count", Quiet.count("ModStateTest#2", false) == 0);
        ok("the first ones are logged", Quiet.logged(1) && Quiet.logged(Quiet.FIRST));
        ok("then it goes quiet", !Quiet.logged(Quiet.FIRST + 1) && !Quiet.logged(Quiet.EVERY - 1));
        ok("and reports again every EVERY-th", Quiet.logged(Quiet.EVERY) && Quiet.logged(2 * Quiet.EVERY));
        try {
            Quiet.note(null, null);
            Quiet.note("ModStateTest#3", null);
            ok("note itself never throws", true);
        } catch (Throwable t) {
            ok("note itself never throws", false);
        }
    }

    private static int body(String text) {
        byte[] b = text.getBytes();
        return IpcFile.body(b, b.length);
    }

    // The IPC end line: a file counts only when it ends with "end\n" on a line of its own.
    private static void ipcEnd() {
        ok("complete nav file", body("1 1 4 1 0 0 300 20 1 1 5 Main St\n4 1000 60\nend\n") == 43);
        ok("complete media file", body("3 Song\tArtist\nend\n") == 14);
        ok("end line alone", body("end\n") == 0);
        ok("torn: no end line", body("1 1 4 1 0 0 300 20 1 1 5 Main") == -1);
        ok("torn: end line cut", body("3 Song\nen") == -1);
        ok("torn: no final newline", body("3 Song\nend") == -1);
        ok("road merely ends in end", body("1 2 3 Weekend\n") == -1);
        ok("empty", body("") == -1);
        ok("CR LF end line rejected", body("3 Song\r\nend\r\n") == -1);
        ok("null buffer", IpcFile.body(null, 4) == -1);
        ok("n beyond the buffer", IpcFile.body(new byte[2], 4) == -1);
        byte[] big = "xx\nend\nyy".getBytes();
        ok("length counts, not the buffer end", IpcFile.body(big, 7) == 3);
    }

    private static String pad(String s) {
        StringBuffer b = new StringBuffer(s);
        while (b.length() < 24) b.append(' ');
        return b.toString();
    }

    private static Object[] ints(int[] v) {
        Object[] o = new Object[v.length];
        for (int i = 0; i < v.length; i++) o[i] = new Integer(v[i]);
        return o;
    }

    private static void keyTap() {
        eq("key line", KeyPanelTap.line("n", 3, "updateKey2", 7, ints(new int[]{4, 40, 1, 0, 1})),
                "keytap n i3 updateKey2 4 40 1 0 1");
        eq("unknown method name shows its index", KeyPanelTap.line("r", 0, null, 12, ints(new int[]{1})),
                "keytap r i0 #12 1");
        eq("no args", KeyPanelTap.args(null), "-");
        eq("array args", KeyPanelTap.args(new Object[]{new int[]{25, 23}, new String[]{"a", "b"}, null}),
                "[25,23] [a,b] null");
        ok("wheel key logged", !KeyPanelTap.skipped("updateKey2", ints(new int[]{4, 40, 1, 0, 1})));
        ok("wheel encoder logged", !KeyPanelTap.skipped("updateEncoder2", ints(new int[]{4, 40, 1, 0, 1})));
        ok("touchpad key left out", KeyPanelTap.skipped("updateKey2", ints(new int[]{9, 1, 1, 0, 1})));
        ok("touchscreen key left out", KeyPanelTap.skipped("updateKey2", ints(new int[]{14, 1, 1, 0, 1})));
        ok("proximity left out", KeyPanelTap.skipped("updateProximity", ints(new int[]{1, 2, 1})));
        ok("gesture left out", KeyPanelTap.skipped("updateGesture2", new Object[0]));
        ok("other method logged", !KeyPanelTap.skipped("lastKey", ints(new int[]{4, 40, 1})));
        ok("unknown method logged", !KeyPanelTap.skipped(null, null));
        ok("key without args logged", !KeyPanelTap.skipped("updateKey2", null));
    }

    public static void main(String[] args) {
        MIBLogger.getInstance().setLogLevel(MIBLogger.SILENT);   // the key handling logs every key
        String[] names = { "cluster state line", "wheel view key", "wheel mode key", "swallowed exceptions",
                           "ipc end line", "insets templates", "key panel tap", "GEM settings" };
        for (int i = 0; i < names.length; i++) {
            int before = failed;
            switch (i) {
                case 0: stateLine(); break;
                case 1: viewKey(); break;
                case 2: modeKey(); break;
                case 3: quiet(); break;
                case 4: ipcEnd(); break;
                case 5: insetsTemplates(); break;
                case 6: keyTap(); break;
                default: gemSettings(); break;
            }
            System.out.println(pad(names[i]) + (failed == before ? "ok" : "FAILED"));
        }
        System.out.println(failed == 0 ? "all tests passed" : "TESTS FAILED");
        if (failed != 0) {
            System.exit(1);
        }
    }
}
