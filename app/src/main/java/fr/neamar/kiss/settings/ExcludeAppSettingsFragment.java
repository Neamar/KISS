package fr.neamar.kiss.settings;

import static fr.neamar.kiss.dataprovider.ProviderName.SHORTCUTS;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreference;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import fr.neamar.kiss.DataHandler;
import fr.neamar.kiss.IconsHandler;
import fr.neamar.kiss.KissApplication;
import fr.neamar.kiss.R;
import fr.neamar.kiss.dataprovider.ShortcutsProvider;
import fr.neamar.kiss.pojo.AppPojo;
import fr.neamar.kiss.pojo.NameComparator;
import fr.neamar.kiss.pojo.ShortcutPojo;
import fr.neamar.kiss.preference.DialogShowingPreference;
import fr.neamar.kiss.utils.Utilities;

public class ExcludeAppSettingsFragment extends BaseSettingsFragment {
    /**
     * Which exclusion list to edit, set as an extra in the preferences XML
     */
    private static final String ARG_EXCLUSION = "exclusion";

    @Override
    public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
        addPreferencesFromResource(R.xml.preferences_exclude_app);

        String exclusion = requireArguments().getString(ARG_EXCLUSION);
        if (exclusion != null) {
            switch (exclusion) {
                case "edit-excluded-apps":
                    getPreferenceScreen().setTitle(R.string.ui_excluded_apps);
                    addExcludedAppSettings();
                    break;
                case "edit-excluded-from-app-list-apps":
                    getPreferenceScreen().setTitle(R.string.ui_excluded_from_app_list_apps);
                    addExcludedFromAppListSettings();
                    break;
                case "edit-excluded-from-history-apps":
                    getPreferenceScreen().setTitle(R.string.ui_excluded_from_history_apps);
                    addExcludedFromHistoryAppSettings();
                    break;
                case "edit-searchable-shortcuts-apps":
                    getPreferenceScreen().setTitle(R.string.searchable_shortcuts_apps);
                    DialogShowingPreference reset = findPreference("reset-excluded-list");
                    if (reset != null) {
                        reset.setDialogMessage(R.string.reset_searchable_shortcuts_apps_warn);
                    }
                    addSearchableShortcutsAppSettings();
                    break;
            }
        }
    }

    private void addExcludedAppSettings() {
        addExcludedApps(
                app -> getDataHandler().addToExcluded(app),
                app -> getDataHandler().removeFromExcluded(app),
                AppPojo::isExcluded,
                "excluded-apps",
                app -> getDataHandler().getExcluded().contains(app.getComponentName()),
                AppPojo::setExcluded,
                app -> true,
                R.string.excluded_app_list_erased
        );
    }

    private void addExcludedFromAppListSettings() {
        addExcludedApps(
                app -> getDataHandler().addToExcludedFromAppList(app),
                app -> getDataHandler().removeFromExcludedFromAppList(app),
                AppPojo::isExcludedFromAppList,
                DataHandler.PREF_KEY_EXCLUDED_FROM_APP_LIST,
                app -> getDataHandler().getExcludedFromAppList().contains(app.getComponentName()),
                AppPojo::setExcludedFromAppList,
                app -> true,
                R.string.excluded_app_list_erased
        );
    }

    private void addExcludedFromHistoryAppSettings() {
        addExcludedApps(
                app -> getDataHandler().addToExcludedFromHistory(app),
                app -> getDataHandler().removeFromExcludedFromHistory(app),
                AppPojo::isExcludedFromHistory,
                "excluded-apps-from-history",
                app -> getDataHandler().getExcludedFromHistory().contains(app.id),
                AppPojo::setExcludedFromHistory,
                app -> true,
                R.string.excluded_app_list_erased
        );
    }

    private void addSearchableShortcutsAppSettings() {
        // Only list apps publishing shortcuts, as loaded by the shortcuts provider
        Set<String> appsWithShortcuts = new HashSet<>();
        ShortcutsProvider shortcutsProvider = getDataHandler().getShortcutsProvider();
        if (shortcutsProvider != null) {
            for (ShortcutPojo shortcut : shortcutsProvider.getPojos()) {
                appsWithShortcuts.add(shortcut.getUserHandle().addUserSuffixToString(shortcut.packageName, '#'));
            }
        }
        Function<AppPojo, Boolean> isSearchable = app -> getDataHandler().getAppsWithSearchableShortcuts().contains(app.userHandle.addUserSuffixToString(app.packageName, '#'));
        addExcludedApps(
                app -> getDataHandler().addToAppsWithSearchableShortcuts(app),
                app -> getDataHandler().removeFromAppsWithSearchableShortcuts(app),
                isSearchable,
                "apps-with-searchable-shortcuts",
                isSearchable,
                // Read at search time, nothing to update on the app
                (app, searchable) -> {
                },
                app -> appsWithShortcuts.contains(app.userHandle.addUserSuffixToString(app.packageName, '#')),
                R.string.searchable_shortcuts_apps_erased
        );
    }

    private void addExcludedApps(
            @NonNull Consumer<AppPojo> onExcludedListener,
            @NonNull Consumer<AppPojo> onIncludedListener,
            @NonNull Function<AppPojo, Boolean> isExcludedCallback,
            @NonNull String prefKey,
            @NonNull Function<AppPojo, Boolean> isExcludedInPrefs,
            @NonNull BiConsumer<AppPojo, Boolean> setExcluded,
            @NonNull Predicate<AppPojo> isListed,
            @StringRes int erasedMessage
    ) {
        List<AppPojo> appList = getDataHandler().getApplications();
        IconsHandler iconsHandler = KissApplication.getApplication(requireContext()).getIconsHandler();

        AppPojo[] apps;
        if (appList != null) {
            apps = appList.stream().filter(isListed).toArray(AppPojo[]::new);
        } else {
            apps = new AppPojo[0];
        }
        Arrays.sort(apps, new NameComparator());

        final PreferenceScreen excludedAppsScreen = getPreferenceScreen();
        final SwitchPreference[] switches = new SwitchPreference[apps.length];
        for (int i = 0; i < apps.length; i++) {
            switches[i] = createExcludeAppSwitch(requireContext(), iconsHandler, isExcludedCallback, apps[i], onExcludedListener, onIncludedListener);

            excludedAppsScreen.addPreference(switches[i]);
        }

        setOnDialogClosedListener("reset-excluded-list", (pref, positiveResult) -> {
            if (positiveResult) {
                getPrefs().edit().putStringSet(prefKey, null).apply();
                // Sync apps and switches with the default list, which may not be empty (KISS itself)
                for (int i = 0; i < apps.length; i++) {
                    boolean excluded = isExcludedInPrefs.apply(apps[i]);
                    getDataHandler().updateApp(apps[i], app -> setExcluded.accept(app, excluded));
                    switches[i].setChecked(excluded);
                }
                // Shortcuts depend on both the excluded apps and the apps excluded from shortcuts
                getDataHandler().reload(SHORTCUTS);
                Toast.makeText(getContext(), erasedMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private SwitchPreference createExcludeAppSwitch(
            @NonNull Context context,
            @NonNull IconsHandler iconsHandler,
            @NonNull Function<AppPojo, Boolean> isExcludedCallback,
            final @NonNull AppPojo app,
            @NonNull Consumer<AppPojo> onExcludedListener,
            @NonNull Consumer<AppPojo> onIncludedListener
    ) {
        final SwitchPreference switchPreference = new SwitchPreference(context);

        switchPreference.setIcon(R.drawable.ic_launcher_white);
        Utilities.runAsync((task) -> {
            final ComponentName componentName = new ComponentName(app.packageName, app.activityName);
            return iconsHandler.getDrawableIconForPackage(context, componentName, app.userHandle);
        }, (task, result) -> {
            if (!task.isCancelled()) {
                switchPreference.setIcon((Drawable) result);
            }
        });

        switchPreference.setTitle(app.getName());
        switchPreference.setSummary(app.getComponentName());

        switchPreference.setChecked(isExcludedCallback.apply(app));
        switchPreference.setOnPreferenceChangeListener(
                (preference, newValue) -> {
                    boolean becameExcluded = newValue != null && (boolean) newValue;

                    if (becameExcluded) {
                        onExcludedListener.accept(app);
                    } else {
                        onIncludedListener.accept(app);
                    }

                    return true;
                }
        );
        return switchPreference;
    }
}
