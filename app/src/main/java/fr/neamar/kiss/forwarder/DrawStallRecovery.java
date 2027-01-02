package fr.neamar.kiss.forwarder;

import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.view.Display;
import android.view.View;
import android.view.ViewTreeObserver;

import fr.neamar.kiss.MainActivity;
import fr.neamar.kiss.ui.DrawStallDetector;
import fr.neamar.kiss.utils.Log;

/**
 * Since Android 14, a launcher sometimes misses the event telling that the display was turned on. Android then refuses
 * to draw its window ("screen_off" in dumpsys): typing and touches still work, but nothing changes on screen, see #2388.
 * There is no way to refresh the display state of a window, so replace it with a new one.
 */
class DrawStallRecovery extends Forwarder {
    private static final String TAG = DrawStallRecovery.class.getSimpleName();

    /**
     * Draws requested after coming back to KISS, to notice the problem before the user does.
     * There must be more of them than draws the detector tolerates.
     */
    private static final int PROBES = 6;
    private static final int PROBE_DELAY = 200;

    /**
     * Never replace the window more often, in case it doesn't help
     */
    private static final int MIN_RECOVERY_INTERVAL = 30_000;
    private static long lastRecovery = -MIN_RECOVERY_INTERVAL;

    private final DrawStallDetector detector = new DrawStallDetector();
    private final Runnable probe = this::probe;
    private View decorView;
    private boolean isListening = false;
    private int remainingProbes = 0;

    private final ViewTreeObserver.OnPreDrawListener onPreDrawListener = () -> {
        detector.onPreDraw();
        return true;
    };
    private final ViewTreeObserver.OnDrawListener onDrawListener = detector::onDraw;

    DrawStallRecovery(MainActivity mainActivity) {
        super(mainActivity);
    }

    void onResume() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return;
        }
        decorView = mainActivity.getWindow().getDecorView();
        remainingProbes = PROBES;
        decorView.removeCallbacks(probe);
        decorView.postDelayed(probe, PROBE_DELAY);
    }

    void onPause() {
        if (decorView == null) {
            return;
        }
        decorView.removeCallbacks(probe);
        if (isListening) {
            decorView.getViewTreeObserver().removeOnPreDrawListener(onPreDrawListener);
            decorView.getViewTreeObserver().removeOnDrawListener(onDrawListener);
            isListening = false;
        }
        detector.reset();
    }

    private void probe() {
        if (!isListening) {
            decorView.getViewTreeObserver().addOnPreDrawListener(onPreDrawListener);
            decorView.getViewTreeObserver().addOnDrawListener(onDrawListener);
            isListening = true;
        }

        if (!isExpectedToDraw()) {
            // Behind the lock screen, a dialog or the notification shade: wait for the window to be back
            detector.reset();
            remainingProbes = PROBES;
            decorView.postDelayed(probe, PROBE_DELAY);
            return;
        }

        if (detector.isStalled()) {
            replaceWindow();
            return;
        }

        if (remainingProbes-- > 0) {
            decorView.invalidate();
            decorView.postDelayed(probe, PROBE_DELAY);
        }
    }

    private boolean isExpectedToDraw() {
        Display display = decorView.getDisplay();
        return decorView.hasWindowFocus() && display != null && display.getState() == Display.STATE_ON;
    }

    private void replaceWindow() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastRecovery < MIN_RECOVERY_INTERVAL) {
            Log.w(TAG, "Window is still not drawn, although it was replaced recently");
            return;
        }
        lastRecovery = now;
        Log.w(TAG, "Window is not drawn although the display is on, replacing it");

        // Activity.recreate() is not enough: it keeps the window, and its wrong display state
        Intent intent = new Intent(Intent.ACTION_MAIN)
                .addCategory(mainActivity.isKissDefaultLauncher() ? Intent.CATEGORY_HOME : Intent.CATEGORY_LAUNCHER)
                .setClass(mainActivity, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        mainActivity.startActivity(intent);
    }
}
