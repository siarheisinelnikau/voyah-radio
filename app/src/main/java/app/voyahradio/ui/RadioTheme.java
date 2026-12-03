package app.voyahradio.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.util.TypedValue;

import app.voyahradio.R;

final class RadioTheme {
    private RadioTheme() {}

    static Context configure(Context context, String mode) {
        int night = "light".equals(mode) ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES;
        Configuration override = new Configuration();
        Configuration current = context.getResources().getConfiguration();
        override.setLocales(current.getLocales());
        override.uiMode = (current.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
        return context.createConfigurationContext(override);
    }

    static void apply(Activity activity, String theme) {
        activity.setTheme("amber".equals(theme) ? R.style.RadioTheme_Amber : R.style.RadioTheme);
    }

    static int color(Context context, int role) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(role, value, true);
        return value.data;
    }
}
