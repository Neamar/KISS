package fr.neamar.kiss.forwarder;

import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO;
import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RelativeLayout;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.StyleableRes;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsAnimationCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.preference.PreferenceManager;

import java.util.List;

import fr.neamar.kiss.MainActivity;
import fr.neamar.kiss.R;
import fr.neamar.kiss.UIColors;
import fr.neamar.kiss.result.TagDummyResult;
import fr.neamar.kiss.utils.ViewGroupUtils;

// Deals with any settings in the "User Interface" setting sub-screen
public class InterfaceTweaks extends Forwarder {
    InterfaceTweaks(MainActivity mainActivity) {
        super(mainActivity);

        // Setting the theme needs to be done before setContentView()
        applyTheme(mainActivity, prefs);
    }

    public static void applyTheme(Activity act, SharedPreferences prefs) {
        String theme = getTheme(prefs);
        switch (theme) {
            case "transparent":
                act.setTheme(R.style.AppThemeTransparent);
                break;
            case "semi-transparent":
                act.setTheme(R.style.AppThemeSemiTransparent);
                break;
            case "amoled-dark":
                act.setTheme(R.style.AppThemeAmoledDark);
                break;
            case "opaque":
            default:
                act.setTheme(R.style.AppTheme);
        }

        UIColors.applyOverlay(act, prefs);

        switch (prefs.getString("results-size", "")) {
            case "smallest":
                act.getTheme().applyStyle(R.style.OverlayResultSizeSmallest, true);
                break;
            case "small":
                act.getTheme().applyStyle(R.style.OverlayResultSizeSmall, true);
                break;
            case "medium":
                act.getTheme().applyStyle(R.style.OverlayResultSizeMedium, true);
                break;
            case "large":
                act.getTheme().applyStyle(R.style.OverlayResultSizeLarge, true);
                break;
            case "largest":
                act.getTheme().applyStyle(R.style.OverlayResultSizeLargest, true);
                break;
            case "default":
            default:
                act.getTheme().applyStyle(R.style.OverlayResultSizeStandard, true);
                break;
        }

        if (prefs.getBoolean("icons-hide", false)) {
            act.getTheme().applyStyle(R.style.OverlayResultSizeNoIcons, true);
        }

        applySystemBarInsets(act.getWindow().getDecorView());
    }

    public static void applySettingsTheme(Activity act, SharedPreferences prefs) {
        String theme = getTheme(prefs);
        switch (theme) {
            case "amoled-dark":
                act.setTheme(R.style.SettingThemeAmoledDark);
                break;
            case "opaque":
            case "semi-transparent":
            case "transparent":
            default:
                act.setTheme(R.style.SettingTheme);
                break;
        }
        UIColors.applyAccentColor(act);
        UIColors.updateThemePrimaryColor(act);
    }

    public static void setDefaultNightMode(@NonNull Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        // special handling of amoled dark theme, there is no light version for this
        String theme = getTheme(prefs);
        if ("amoled-dark".equals(theme)) {
            AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_YES);
            return;
        }

        String darkMode = prefs.getString("night-mode", "follow-system");
        switch (darkMode) {
            case "follow-system":
                AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_FOLLOW_SYSTEM);
                break;
            case "yes":
                AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_YES);
                break;
            case "no":
            default:
                AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_NO);
                break;
        }
    }

    private static String getTheme(SharedPreferences prefs) {
        return prefs.getString("theme", "transparent");
    }

    private static void applySystemBarInsets(View view) {
        applySystemBarInsets(view, view);
    }

    /**
     * Pad {@code view} for the system bars, giving the top inset to {@code topView}.
     * The status bar can't be colored anymore on edge-to-edge, so settings extend their toolbar behind it instead.
     */
    public static void applySystemBarInsets(View view, View topView) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            InsetsPadding insetsPadding = new InsetsPadding(view, topView);
            ViewCompat.setOnApplyWindowInsetsListener(view, insetsPadding);
            ViewCompat.setWindowInsetsAnimationCallback(view, insetsPadding);
        }
    }

    /**
     * Applies the system bars and keyboard insets as padding, following the keyboard while it slides in or out
     * instead of jumping to its final position when the animation starts.
     */
    private static class InsetsPadding extends WindowInsetsAnimationCompat.Callback implements androidx.core.view.OnApplyWindowInsetsListener {
        private static final int TYPES = WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime();
        private final View view;
        private final View topView;
        private boolean keyboardAnimating = false;

        InsetsPadding(View view, View topView) {
            super(DISPATCH_MODE_STOP);
            this.view = view;
            this.topView = topView;
        }

        @NonNull
        @Override
        public WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
            Insets systemBars = insets.getInsets(TYPES);
            // While the keyboard animates, the bottom padding is driven by onProgress() instead of the end state
            v.setPadding(systemBars.left, 0, systemBars.right, keyboardAnimating ? v.getPaddingBottom() : systemBars.bottom);
            topView.setPadding(topView.getPaddingLeft(), systemBars.top, topView.getPaddingRight(), topView.getPaddingBottom());
            return WindowInsetsCompat.CONSUMED;
        }

        @Override
        public void onPrepare(@NonNull WindowInsetsAnimationCompat animation) {
            if ((animation.getTypeMask() & WindowInsetsCompat.Type.ime()) != 0) {
                keyboardAnimating = true;
            }
        }

        @NonNull
        @Override
        public WindowInsetsCompat onProgress(@NonNull WindowInsetsCompat insets, @NonNull List<WindowInsetsAnimationCompat> runningAnimations) {
            if (keyboardAnimating) {
                view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), insets.getInsets(TYPES).bottom);
            }
            return insets;
        }

        @Override
        public void onEnd(@NonNull WindowInsetsAnimationCompat animation) {
            if ((animation.getTypeMask() & WindowInsetsCompat.Type.ime()) != 0) {
                keyboardAnimating = false;
                ViewCompat.requestApplyInsets(view);
            }
        }
    }

    void onCreate() {
        UIColors.clearColorCache();
        UIColors.updateThemePrimaryColor(mainActivity);
        applyRoundedCorners(mainActivity);
        swapKissButtonWithMenu(mainActivity);

        // Transparent Search and Favorites bar
        if (prefs.getBoolean("transparent-favorites", true) && isExternalFavoriteBarEnabled()) {
            mainActivity.favoritesBar.setBackgroundResource(android.R.color.transparent);
        }
        if (prefs.getBoolean("transparent-search", false)) {
            mainActivity.findViewById(R.id.searchEditLayout).setBackgroundResource(android.R.color.transparent);
            mainActivity.searchEditText.setBackgroundResource(android.R.color.transparent);

            @ColorInt int textColor = UIColors.getResultColor(mainActivity);
            mainActivity.searchEditText.setTextColor(textColor);

            float textShadowRadius = getTextShadowRadius();
            @ColorInt int shadowColor = getResultShadowColor();
            mainActivity.searchEditText.setShadowLayer(textShadowRadius, 1, 2, shadowColor);

            @ColorInt int primaryColor = UIColors.getPrimaryColor(mainActivity);
            mainActivity.menuButton.setImageTintList(ColorStateList.valueOf(primaryColor));
            mainActivity.clearButton.setImageTintList(ColorStateList.valueOf(primaryColor));
        }

        if (prefs.getBoolean("pref-hide-search-bar-hint", false)) {
            mainActivity.searchEditText.setHint("");
        }

        // Shift the separator by the icon slot, so it follows result size and hidden icons
        Drawable divider = mainActivity.list.getDivider();
        if (divider != null) {
            TypedArray a = mainActivity.obtainStyledAttributes(new int[]{R.attr.resultIconSize});
            int inset = a.getDimensionPixelSize(0, 0) + mainActivity.getResources().getDimensionPixelSize(R.dimen.result_separator_margin);
            a.recycle();
            int dividerHeight = mainActivity.list.getDividerHeight();
            // The icon slot is on the right in RTL layouts
            boolean rtl = mainActivity.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            mainActivity.list.setDivider(new InsetDrawable(divider, rtl ? 0 : inset, 0, rtl ? inset : 0, 0));
            mainActivity.list.setDividerHeight(dividerHeight);
        }

        if (prefs.getBoolean("large-result-list-margins", false)) {
            ViewGroup.LayoutParams params = mainActivity.listContainer.getLayoutParams();
            if (params instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) params;

                int size = mainActivity.getResources().getDimensionPixelSize(R.dimen.list_margin_horizontal_large);
                marginLayoutParams.setMargins(size, marginLayoutParams.topMargin, size, marginLayoutParams.bottomMargin);
                marginLayoutParams.setMarginStart(size);
                marginLayoutParams.setMarginEnd(size);
            }
        }
    }

    void onResume() {
        boolean largeSearchBar = prefs.getBoolean("large-search-bar", false);
        Resources res = mainActivity.getResources();
        int searchHeight;
        if (largeSearchBar) {
            searchHeight = res.getDimensionPixelSize(R.dimen.large_bar_height);
        } else {
            searchHeight = res.getDimensionPixelSize(R.dimen.bar_height);
        }

        mainActivity.findViewById(R.id.searchEditLayout).getLayoutParams().height = searchHeight;
        mainActivity.kissBar.getLayoutParams().height = searchHeight;
        mainActivity.findViewById(R.id.embeddedFavoritesBar).getLayoutParams().height = searchHeight;
    }

    private void applyRoundedCorners(MainActivity mainActivity) {
        if (prefs.getBoolean("pref-rounded-bars", true)) {
            mainActivity.kissBar.setBackgroundResource(R.drawable.rounded_kiss_bar);
            mainActivity.findViewById(R.id.externalFavoriteBar).setBackgroundResource(R.drawable.rounded_search_bar);
            mainActivity.findViewById(R.id.searchEditLayout).setBackgroundResource(R.drawable.rounded_search_bar);
        }

        if (prefs.getBoolean("pref-rounded-list", false)) {
            mainActivity.findViewById(R.id.resultLayout).setBackgroundResource(R.drawable.rounded_result_layout);
            mainActivity.findViewById(R.id.main_empty).setBackgroundResource(R.drawable.rounded_result_layout);
            // clip list content to rounded corners
            mainActivity.listContainer.setClipToOutline(true);
        }
    }

    private void swapKissButtonWithMenu(MainActivity mainActivity) {
        if (prefs.getBoolean("pref-swap-kiss-button-with-menu", false)) {
            // swap the content from the left and right button wrappers
            List<View> leftHandSideViews = ViewGroupUtils.removeAndGetDirectChildren(mainActivity.rightHandSideButtonsWrapper);
            List<View> rightHandSideViews = ViewGroupUtils.removeAndGetDirectChildren(mainActivity.leftHandSideButtonsWrapper);
            ViewGroupUtils.addAllViews(mainActivity.rightHandSideButtonsWrapper, rightHandSideViews);
            ViewGroupUtils.addAllViews(mainActivity.leftHandSideButtonsWrapper, leftHandSideViews);
            // align whiteLauncherButton to the right
            RelativeLayout.LayoutParams layoutParams = (RelativeLayout.LayoutParams) mainActivity.whiteLauncherButton.getLayoutParams();
            layoutParams.addRule(RelativeLayout.ALIGN_PARENT_RIGHT, 1);
            layoutParams.addRule(RelativeLayout.ALIGN_PARENT_LEFT, 0);
            layoutParams.addRule(RelativeLayout.ALIGN_PARENT_END, 1);
            layoutParams.addRule(RelativeLayout.ALIGN_PARENT_START, 0);
            // align embeddedFavoritesBar to the left of whiteLauncherButton
            layoutParams = (RelativeLayout.LayoutParams) mainActivity.findViewById(R.id.embeddedFavoritesBar).getLayoutParams();
            layoutParams.addRule(RelativeLayout.RIGHT_OF, 0);
            layoutParams.addRule(RelativeLayout.LEFT_OF, mainActivity.whiteLauncherButton.getId());
            layoutParams.addRule(RelativeLayout.END_OF, 0);
            layoutParams.addRule(RelativeLayout.START_OF, mainActivity.whiteLauncherButton.getId());
        }
    }

    /**
     * @return result shadow color from theme
     */
    @ColorInt
    private int getResultShadowColor() {
        @StyleableRes int[] attrs = new int[]{R.attr.resultShadowColor};
        try (TypedArray ta = mainActivity.obtainStyledAttributes(attrs)) {
            return ta.getColor(0, Color.BLACK);
        }
    }

    /**
     * @return text shadow radius from theme
     */
    private float getTextShadowRadius() {
        @StyleableRes int[] attrs = new int[]{R.attr.textShadowRadius};
        try (TypedArray ta = mainActivity.obtainStyledAttributes(attrs)) {
            return ta.getFloat(0, 0);
        }
    }
    private boolean isExternalFavoriteBarEnabled() {
        return prefs.getBoolean("enable-favorites-bar", true);
    }

    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        UIColors.clearColorCache();
        UIColors.updateThemePrimaryColor(mainActivity);
        TagDummyResult.resetShape();
    }
}
