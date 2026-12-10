package com.vezir.kible.domain.compass;

/**
 * Non-technical user-facing compass health states.
 */
public final class CompassHealth {
    public static final int GOOD = 0;
    public static final int DOUBT = 1;
    public static final int INTERFERENCE = 2;
    public static final int UNRESPONSIVE = 3;
    public static final int UNAVAILABLE = 4;

    private CompassHealth() {
    }
}
