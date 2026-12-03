package app.voyahradio.ui;

/** Timing and arrivals for the radio scene, independent of the platform renderer. */
final class IntroPacing {
    static final float SIGNAL_MS = 760f;
    static final float HANDOFF_MS = 1450f;
    static final float DURATION_MS = 1950f;

    private IntroPacing() {}

    static float span(float value, float begin, float end) {
        return clamp((value - begin) / (end - begin));
    }

    static float ease(float value, float begin, float end) {
        float phase = span(value, begin, end);
        return phase * phase * (3f - 2f * phase);
    }

    static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    static float lerp(float from, float to, float fraction) {
        return from + (to - from) * fraction;
    }

    /** Settings, system pickers, and configuration changes remain within the current visit. */
    static final class Arrivals {
        private boolean away = true;
        private boolean handedOff;

        void handOff() {
            handedOff = true;
        }

        void onStop(boolean changingConfigurations) {
            if (!changingConfigurations && !handedOff) away = true;
        }

        boolean onStart() {
            boolean arrived = away;
            away = false;
            handedOff = false;
            return arrived;
        }
    }
}
