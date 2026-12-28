package company.sala.ring;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** All Ring-generated cues respect Android's haptic settings. No audio is played unless requested. */
final class UxFeedback {
    private UxFeedback() {}
    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("ring-ux", Context.MODE_PRIVATE);
    }
    static void configure(View view) {
        view.setSoundEffectsEnabled(prefs(view.getContext()).getBoolean("buttonSounds", false));
    }
    static void tap(View view) {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
    }
    static void confirmed(View view) {
        view.performHapticFeedback(Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.LONG_PRESS);
    }
    static void error(View view) {
        if (Build.VERSION.SDK_INT >= 30) view.performHapticFeedback(HapticFeedbackConstants.REJECT);
    }
}
