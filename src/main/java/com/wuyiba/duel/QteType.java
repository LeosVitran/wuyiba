package com.wuyiba.duel;

public enum QteType {
    TILT_LEFT,
    TILT_RIGHT,
    HOLD_LAOWU,
    PARRY_SLAM;

    public static QteType byOrdinal(int ord) {
        QteType[] vals = values();
        return (ord >= 0 && ord < vals.length) ? vals[ord] : TILT_LEFT;
    }
}
