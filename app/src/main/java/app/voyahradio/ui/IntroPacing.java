package app.voyahradio.ui;

/** Timing and arrivals for the radio scene, independent of the platform renderer. */
final class IntroPacing {
    private IntroPacing() {}

    static float span(float value, float begin, float end) {
        return clamp((value - begin) / (end - begin));
    }

    static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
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
