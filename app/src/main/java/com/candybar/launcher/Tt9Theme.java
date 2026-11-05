package com.candybar.launcher;

/**
 * TT9's bar can only be light or dark (pref_theme: 1 light, 2 dark). Matched to the interface when it changes:
 * light under S60 (light lists, light softkey bar), dark under Sony Ericsson and Maemo. TT9 reads its settings when it starts, so it is restarted
 * (root) and selected as the keyboard again (stopping the active keyboard makes Android pick another one).
 */
final class Tt9Theme {
    private static final String PREFS = "/data/data/io.github.sspanak.tt9/shared_prefs/io.github.sspanak.tt9_preferences.xml";
    private static final String IME = "io.github.sspanak.tt9/.ime.TraditionalT9";

    private Tt9Theme() { }

    static void match(final String shellId) {
        final String want = Shells.S60.equals(shellId) ? "1" : "2";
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
                        + "ime set " + IME);
            }
        }).start();
    }
}
