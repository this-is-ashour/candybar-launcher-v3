package com.candybar.launcher;

/**
 * TT9's bar can only be light or dark (pref_theme: 1 light, 2 dark). Matched to the interface when it changes:
 * light under S60 and N95 (light lists, light softkey bar), dark under Sony Ericsson and Maemo. TT9 reads its settings when it starts, so it is restarted
 * (root) and selected as the keyboard again (stopping the active keyboard makes Android pick another one).
 * Android switches to another enabled keyboard a moment after the stop, sometimes after our `ime set`:
 * so the selection is checked for a few seconds and set again until TT9 stays.
 */
final class Tt9Theme {
    private static final String PREFS = "/data/data/io.github.sspanak.tt9/shared_prefs/io.github.sspanak.tt9_preferences.xml";
    private static final String IME = "io.github.sspanak.tt9/.ime.TraditionalT9";

    private Tt9Theme() { }

    static void match(final String shellId) {
        final String want = Shells.S60.equals(shellId) || Shells.N95.equals(shellId) ? "1" : "2";
        new Thread(new Runnable() {
            @Override public void run() {
                String bb = "/system/xbin/busybox";
                String line = "<string name=\\\"pref_theme\\\">" + want + "</string>";
                RootFs.run("[ -f " + PREFS + " ] || exit 0; "
                        + bb + " grep -q '" + line.replace("\\\"", "\"") + "' " + PREFS + " && exit 0; "
                        + "am force-stop io.github.sspanak.tt9; "
                        + "if " + bb + " grep -q 'name=\"pref_theme\"' " + PREFS + "; then "
                        + bb + " sed -i 's#<string name=\"pref_theme\">[^<]*</string>#" + line.replace("\\\"", "\"") + "#' " + PREFS + "; "
                        + "else " + bb + " sed -i 's#</map>#    " + line.replace("\\\"", "\"") + "\\n</map>#' " + PREFS + "; fi; "
                        + "ime set " + IME + " >/dev/null; "
                        // the switch to the other keyboard can land after our set: keep TT9 selected (~5 s)
                        + "for i in 1 2 3 4 5 6 7 8 9 10; do sleep 0.5; "
                        + "[ \"$(settings get secure default_input_method)\" = " + IME + " ] || ime set " + IME + " >/dev/null; done");
            }
        }).start();
    }
}
