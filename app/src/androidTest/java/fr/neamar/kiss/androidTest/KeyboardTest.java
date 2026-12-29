package fr.neamar.kiss.androidTest;

import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.actionWithAssertions;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.view.InputDevice;
import android.view.MotionEvent;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.action.GeneralClickAction;
import androidx.test.espresso.action.GeneralLocation;
import androidx.test.espresso.action.Press;
import androidx.test.espresso.action.Tap;
import androidx.test.espresso.intent.Intents;
import androidx.test.filters.LargeTest;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import fr.neamar.kiss.R;
import fr.neamar.kiss.db.DBHelper;

@LargeTest
public class KeyboardTest extends AbstractMainActivityTest {
    private boolean isKeyboardVisible() {
        AtomicBoolean visible = new AtomicBoolean();
        onView(withId(R.id.searchEditText)).check((view, noViewFoundException) -> {
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(view);
            visible.set(insets != null && insets.isVisible(WindowInsetsCompat.Type.ime()));
        });
        return visible.get();
    }

    private void assertKeyboardVisible(boolean expected) {
        // The keyboard is animated in and out by the system
        device.waitForIdle();
        assertThat(device.wait(d -> isKeyboardVisible() == expected, 5000), is(true));
    }

    private static String getKissPackage() {
        return ApplicationProvider.getApplicationContext().getPackageName();
    }

    private void enableKeyboardOnStart() {
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
                .edit().putBoolean("display-keyboard", true).commit();
    }

    private void openSearchResult() {
        // Actually leave KISS: drop the stub that keeps every intent inside it
        Intents.release();
        Intents.init();
        search("batter");
        onView(withText("Battery")).perform(click());
        assertThat(device.wait(Until.gone(By.pkg(getKissPackage()).depth(0)), 10_000), is(true));
    }

    private void pressBackToKiss() {
        device.pressBack();
        assertThat(device.wait(Until.hasObject(By.pkg(getKissPackage()).depth(0)), 10_000), is(true));
        waitForSearch();
    }

    @Test
    public void testKeyboardOnStartDisabled() {
        startAsHome();
        pressHome();
        assertKeyboardVisible(false);

        device.pressBack();
        assertKeyboardVisible(false);

        onView(withId(R.id.launcherButton)).perform(click());
        onView(withId(R.id.whiteLauncherButton)).perform(click());
        assertKeyboardVisible(false);

        onView(withId(R.id.searchEditText)).perform(click());
        assertKeyboardVisible(true);
    }

    @Test
    public void testKeyboardOnStartDisabledAfterResultThenHome() {
        startAsHome();
        openSearchResult();
        pressHome();
        assertKeyboardVisible(false);
    }

    @Test
    public void testKeyboardOnStartDisabledAfterResultThenBack() {
        startAsHome();
        openSearchResult();
        pressBackToKiss();
        assertKeyboardVisible(false);
    }

    @Test
    public void testKeyboardOnStartEnabledAfterAppList() {
        enableKeyboardOnStart();
        startAsHome();
        onView(withId(R.id.launcherButton)).perform(click());
        closeSoftKeyboard();
        onView(withId(R.id.whiteLauncherButton)).perform(click());
        assertKeyboardVisible(false);
    }

    @Test
    public void testKeyboardOnStartEnabledAfterResultThenHome() {
        enableKeyboardOnStart();
        startAsHome();
        openSearchResult();
        pressHome();
        assertKeyboardVisible(true);
    }

    @Test
    public void testKeyboardOnStartEnabledAfterResultThenBack() {
        enableKeyboardOnStart();
        startAsHome();
        openSearchResult();
        pressBackToKiss();
        assertKeyboardVisible(true);
    }

    @Test
    public void testKeyboardOnStartEnabled() {
        enableKeyboardOnStart();
        startAsHome();
        // The keyboard is shown asynchronously: closing it earlier would let it reappear
        assertKeyboardVisible(true);
        closeSoftKeyboard();
        assertKeyboardVisible(false);

        pressHome();
        assertKeyboardVisible(true);
    }

    @Test
    public void testHideKeyboardOnTouchKeepsItForClearButton() {
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
                .edit().putBoolean("hide-keyboard", true).commit();
        startAsHome();

        search("chrome");
        assertKeyboardVisible(true);
        onView(withId(R.id.clearButton)).perform(click());
        assertKeyboardVisible(true);

        search("chrome");
        // Tap the empty top of the list, above the results
        onView(withId(android.R.id.list)).perform(actionWithAssertions(new GeneralClickAction(
                Tap.SINGLE, GeneralLocation.TOP_CENTER, Press.FINGER, InputDevice.SOURCE_UNKNOWN, MotionEvent.BUTTON_PRIMARY)));
        assertKeyboardVisible(false);
    }

    @Test
    public void testHideKeyboardOnTouchLaunchesHistoryResult() {
        Context context = ApplicationProvider.getApplicationContext();
        // Minimalistic mode only shows the history while the keyboard is visible
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putBoolean("hide-keyboard", true)
                .putBoolean("history-hide", true)
                .putBoolean("history-onkeyboard", true)
                .putBoolean("display-keyboard", true)
                .commit();
        ActivityInfo settings = context.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage("com.android.settings"), 0).activityInfo;
        DBHelper.insertHistory(context, "", "app://" + settings.packageName + "/" + settings.name);
        startAsHome();
        // Actually leave KISS: the stub would keep it in front, and pressing home again would then hide the history
        Intents.release();
        Intents.init();

        // The launch only fails when the keyboard closes before the list delivers its click: tap several times to catch it
        for (int i = 0; i < 5; i++) {
            assertKeyboardVisible(true);
            UiObject2 result = device.wait(Until.findObject(By.res(getKissPackage(), "item_app_name")), 5000);
            assertThat(result, notNullValue());
            // A real tap: Espresso's click delivers the list click before the keyboard closes
            device.click(result.getVisibleCenter().x, result.getVisibleCenter().y);
            assertThat("launch " + i, device.wait(Until.gone(By.pkg(getKissPackage()).depth(0)), 5000), is(true));
            pressHome();
        }
    }
}
