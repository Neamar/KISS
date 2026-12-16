package fr.neamar.kiss.dataprovider;

import static fr.neamar.kiss.dataprovider.ProviderName.SHORTCUTS;

import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.Build;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import java.util.List;
import java.util.Set;

import fr.neamar.kiss.DataHandler;
import fr.neamar.kiss.KissApplication;
import fr.neamar.kiss.R;
import fr.neamar.kiss.loader.LoadShortcutsPojos;
import fr.neamar.kiss.loader.PackageNameFilter;
import fr.neamar.kiss.normalizer.StringNormalizer;
import fr.neamar.kiss.pojo.ShortcutPojo;
import fr.neamar.kiss.searcher.Searcher;
import fr.neamar.kiss.utils.Log;
import fr.neamar.kiss.utils.ShortcutUtil;
import fr.neamar.kiss.utils.fuzzy.FuzzyScore;
import fr.neamar.kiss.utils.fuzzy.MatchInfo;

public class ShortcutsProvider extends Provider<ShortcutPojo> {
    private static boolean notifiedKissNotDefaultLauncher = false;
    protected static final String TAG = ShortcutsProvider.class.getSimpleName();

    @Override
    public void onCreate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isRestrictedMode()) {
            final LauncherApps launcher = ContextCompat.getSystemService(this, LauncherApps.class);
            assert launcher != null;

            launcher.registerCallback(new LauncherAppsCallback() {
                @Override
                public void onShortcutsChanged(@NonNull String packageName, @NonNull List<ShortcutInfo> shortcuts, @NonNull android.os.UserHandle user) {
                    if (isAnyShortcutVisible(shortcuts)) {
                        Log.d(TAG, "Shortcuts changed for " + packageName);
                        KissApplication.getApplication(ShortcutsProvider.this).getDataHandler().reload(new PackageNameFilter(packageName), SHORTCUTS);
                    }
                }

                private boolean isAnyShortcutVisible(List<ShortcutInfo> shortcuts) {
                    DataHandler dataHandler = KissApplication.getApplication(ShortcutsProvider.this).getDataHandler();
                    Set<String> excludedApps = dataHandler.getExcluded();

                    for (ShortcutInfo shortcutInfo : shortcuts) {
                        if (ShortcutUtil.isShortcutVisible(ShortcutsProvider.this, shortcutInfo, excludedApps)) {
                            return true;
                        }
                    }
                    return false;
                }
            });
        }

        super.onCreate();
    }

    @Override
    public void reload(ReloadFilter filter) {
        super.reload(filter);
        // If the user tries to add a new shortcut, but KISS isn't the default launcher
        // AND the services are not running (low memory), then we won't be able to
        // spawn a new service on Android 8.1+.

        try {
            this.initialize(new LoadShortcutsPojos(this, filter));
        } catch (IllegalStateException e) {
            if (!notifiedKissNotDefaultLauncher) {
                // Only display this message once per process
                Toast.makeText(this, R.string.unable_to_initialize_shortcuts, Toast.LENGTH_LONG).show();
            }
            notifiedKissNotDefaultLauncher = true;
            Log.w(TAG, "Unable to initialize shortcuts", e);
        }
    }

    @Override
    public void requestResults(String query, Searcher searcher) {
        StringNormalizer.Result queryNormalized = StringNormalizer.normalizeWithResult(query, false);
        if (queryNormalized.codePoints.length == 0) {
            return;
        }

        FuzzyScore fuzzyScore = new FuzzyScore(queryNormalized.codePoints, false);

        DataHandler dataHandler = KissApplication.getApplication(this).getDataHandler();
        Set<String> excludedFavoriteIds = dataHandler.getExcludedFavorites();
        Set<String> appsWithSearchableShortcuts = dataHandler.getAppsWithSearchableShortcuts();

        for (ShortcutPojo pojo : getPojos()) {
            // only pinned shortcuts are searchable, unless the user opted the app in; others are listed in the menu of their app
            // exclude favorites from results
            if ((!pojo.isPinned() && !appsWithSearchableShortcuts.contains(pojo.getUserHandle().addUserSuffixToString(pojo.packageName, '#')))
                    || excludedFavoriteIds.contains(pojo.getFavoriteId())) {
                continue;
            }

            MatchInfo matchInfo = fuzzyScore.match(pojo.normalizedName.codePoints);
            boolean match = pojo.updateMatchingRelevance(matchInfo, false);

            // the short label, shown in the menu of the app, is searchable too
            if (pojo.getNormalizedMenuName() != null) {
                matchInfo = fuzzyScore.match(pojo.getNormalizedMenuName().codePoints);
                match = pojo.updateMatchingRelevance(matchInfo, match);
            }

            // check relevance for tags
            match = pojo.updateTagsMatchingRelevance(fuzzyScore, match);

            if (match && !searcher.addResult(pojo)) {
                return;
            }
        }
    }
}
