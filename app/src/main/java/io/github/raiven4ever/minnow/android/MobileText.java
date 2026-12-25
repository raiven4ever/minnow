package io.github.raiven4ever.minnow.android;

import io.github.raiven4ever.minnow.R;
import io.github.raiven4ever.minnow.session.Platform;

final class MobileText {
    private MobileText() {}

    static int id(Platform.Text text) {
        return switch (text) {
            case checking -> R.string.checking;
            case maia_thinking -> R.string.maia_thinking;
            case white -> R.string.white;
            case black -> R.string.black;
            case turn -> R.string.turn;
            case check -> R.string.check;
            case attempt_ended -> R.string.attempt_ended;
            case complete -> R.string.complete;
        };
    }
}
