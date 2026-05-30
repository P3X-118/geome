package com.dedicatedcode.reitti.dto.sharing;

import java.util.Locale;

/**
 * A location share's fidelity. pin_drop = static last-known pin (low-fidelity);
 * live = the viewer may poll for continuous updates (paid `eagledrive-live`
 * capability tier is required to publish a live share — enforced in code).
 */
public enum ShareMode {
    PIN_DROP, LIVE;

    public String dbValue() { return name().toLowerCase(Locale.ROOT); }

    public static ShareMode fromDb(String v) {
        return ShareMode.valueOf(v.toUpperCase(Locale.ROOT));
    }
}
