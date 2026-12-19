package fr.neamar.kiss.searcher;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import fr.neamar.kiss.KissApplication;
import fr.neamar.kiss.MainActivity;
import fr.neamar.kiss.db.HistoryMode;
import fr.neamar.kiss.pojo.Pojo;
import fr.neamar.kiss.pojo.PojoWithTags;
import fr.neamar.kiss.pojo.ShortcutPojo;

/**
 * Returns a list of all results that match the specified pojo with tags.
 */
public abstract class PojoWithTagSearcher extends Searcher {

    private final SharedPreferences prefs;

    public PojoWithTagSearcher(MainActivity activity, String query) {
        super(activity, query, false);
        prefs = PreferenceManager.getDefaultSharedPreferences(activity);
    }

    @Override
    protected Void doInBackground(Void... voids) {
        MainActivity activity = activityWeakReference.get();
        if (activity == null)
            return null;

        KissApplication.getApplication(activity).getDataHandler().requestAllRecords(this);

        return null;
    }

    @Override
    public boolean addResults(List<? extends Pojo> pojos) {
        MainActivity activity = activityWeakReference.get();
        if (activity == null) {
            return false;
        }

        Set<String> appsWithSearchableShortcuts = KissApplication.getApplication(activity).getDataHandler().getAppsWithSearchableShortcuts();
        List<Pojo> filteredPojos = new ArrayList<>();
        for (Pojo pojo : pojos) {
            if (!(pojo instanceof PojoWithTags)) {
                continue;
            }
            // unpinned shortcuts are only listed in the menu of their app, unless the user opted the app in
            if (pojo instanceof ShortcutPojo) {
                ShortcutPojo shortcut = (ShortcutPojo) pojo;
                if (!shortcut.isPinned() && !appsWithSearchableShortcuts.contains(shortcut.getUserHandle().addUserSuffixToString(shortcut.packageName, '#'))) {
                    continue;
                }
            }
            PojoWithTags pojoWithTags = (PojoWithTags) pojo;
            if (acceptPojo(pojoWithTags)) {
                filteredPojos.add(pojoWithTags);
            }
        }

        KissApplication.getApplication(activity).getDataHandler().applyRelevanceFromHistory(filteredPojos, getTaggedResultSortMode());

        return super.addResults(filteredPojos);
    }

    @NonNull
    private HistoryMode getTaggedResultSortMode() {
        String sortMode = prefs.getString("tagged-result-sort-mode", "default");
        if ("default".equals(sortMode)) {
            return KissApplication.getApplication(activityWeakReference.get()).getDataHandler().getHistoryMode();
        }
        return HistoryMode.valueById(sortMode);

    }

    protected int getMaxResultCount() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected String getHighlightQuery() {
        // query is a tag name (or a marker like <untagged>), not something the user typed
        return null;
    }

    abstract protected boolean acceptPojo(PojoWithTags pojoWithTags);
}
