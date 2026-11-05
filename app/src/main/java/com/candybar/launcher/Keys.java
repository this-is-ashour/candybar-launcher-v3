package com.candybar.launcher;

import android.view.KeyEvent;

/** Normalises the ZMI Z1 hardware keys into logical keypad keys. Verify mapping with the key-test mode. */
public final class Keys {
    public static final int NONE = 0, LSK = 1, RSK = 2, SELECT = 3, UP = 4, DOWN = 5, LEFT = 6, RIGHT = 7,
            CALL = 8, END = 9, DIGIT = 10, STAR = 11, POUND = 12, CLEAR = 13;

    private Keys() { }

    public static int map(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_SOFT_LEFT:
            case KeyEvent.KEYCODE_MENU:
                return LSK;
            case KeyEvent.KEYCODE_SOFT_RIGHT:
            case KeyEvent.KEYCODE_BACK:
                return RSK;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                return SELECT;
            case KeyEvent.KEYCODE_DPAD_UP: return UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return RIGHT;
            case KeyEvent.KEYCODE_CALL: return CALL;
            case KeyEvent.KEYCODE_ENDCALL: return END;
            case KeyEvent.KEYCODE_STAR: return STAR;
            case KeyEvent.KEYCODE_POUND: return POUND;
            case KeyEvent.KEYCODE_DEL:
            case KeyEvent.KEYCODE_CLEAR:
                return CLEAR;
            default:
                if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) return DIGIT;
                return NONE;
        }
    }
}
