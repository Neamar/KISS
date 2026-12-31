package fr.neamar.kiss.dataprovider.simpleprovider;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.os.Build;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

import java.lang.ref.WeakReference;
import java.util.List;

import fr.neamar.kiss.R;
import fr.neamar.kiss.normalizer.StringNormalizer;
import fr.neamar.kiss.pojo.SearchPojo;
import fr.neamar.kiss.pojo.SearchPojoType;
import fr.neamar.kiss.searcher.Searcher;
import fr.neamar.kiss.utils.PackageManagerUtils;
import fr.neamar.kiss.utils.fuzzy.FuzzyScore;
import fr.neamar.kiss.utils.fuzzy.MatchInfo;

public class PrivateSpaceProvider extends SimpleProvider<SearchPojo> {
    private final static String SCHEME = "privatespace://";
    private final WeakReference<Context> contextReference;

    public PrivateSpaceProvider(Context context) {
        this.contextReference = new WeakReference<>(context);
    }

    @Override
    public void requestResults(String query, Searcher searcher) {
        if (android.os.Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }

        Context context = contextReference.get();
        if (context == null) {
            return;
        }

        StringNormalizer.Result queryNormalized = StringNormalizer.normalizeWithResult(query, false);
        if (queryNormalized.codePoints.length == 0) {
            return;
        }

        UserHandle privateUser = getPrivateUser(context);
        if (privateUser == null || isPrivateSpaceUnlocked(context, privateUser) || !isUnlockEntryPointHidden(context)) {
            return;
        }

        String unlockString = context.getString(R.string.unlock_private_space);

        FuzzyScore fuzzyScore = new FuzzyScore(queryNormalized.codePoints, true);
        MatchInfo matchInfo = fuzzyScore.match(unlockString);
        // do not show unlock entry immediately when something matched
        if (matchInfo.match && (matchInfo.getMatchedIndices().size() >= (unlockString.length() / 3))) {
            SearchPojo pojo = new SearchPojo(SCHEME, query, "", SearchPojoType.PRIVATE_SPACE);
            pojo.relevance = -400;
            searcher.addResult(pojo);
        }
    }

    @Override
    public void reload() {
    }

    @RequiresApi(api = Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private UserHandle getPrivateUser(@NonNull Context context) {
        LauncherApps launcher = ContextCompat.getSystemService(context, LauncherApps.class);
        List<UserHandle> users = launcher.getProfiles();

        for (UserHandle user : users) {
            if (PackageManagerUtils.isPrivateProfile(launcher, user)) {
                return user;
            }
        }
        return null;
    }

    @RequiresApi(api = Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private boolean isPrivateSpaceUnlocked(@NonNull Context context, @NonNull UserHandle privateUser) {
        UserManager manager = ContextCompat.getSystemService(context, UserManager.class);
        return !manager.isQuietModeEnabled(privateUser);
    }

    @RequiresApi(api = Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private boolean isUnlockEntryPointHidden(@NonNull Context context) {
        try {
            return Settings.Secure.getInt(context.getContentResolver(), "hide_privatespace_entry_point", 0) == 1;
        } catch (SecurityException e) {
            // Not readable, showing the lock entry is the safe default.
            return false;
        }
    }

    public boolean isPrivateSpaceMenuItemVisible() {
        if (android.os.Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            Context context = contextReference.get();
            if (context != null) {
                UserHandle privateUser = getPrivateUser(context);
                if (privateUser != null) {
                    return isPrivateSpaceUnlocked(context, privateUser) || !isUnlockEntryPointHidden(context);
                }
            }
        }
        return false;

    }

    public void toggleState() {
        if (android.os.Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            Context context = contextReference.get();
            if (context != null) {
                UserHandle user = getPrivateUser(context);
                if (user != null) {
                    final UserManager manager = ContextCompat.getSystemService(context, UserManager.class);
                    manager.requestQuietModeEnabled(!manager.isQuietModeEnabled(user), user);
                }
            }
        }
    }

    @StringRes
    public int getToggleStateLabel() {
        if (android.os.Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            Context context = contextReference.get();
            if (context != null) {
                UserHandle privateUser = getPrivateUser(context);
                if (privateUser != null && isPrivateSpaceUnlocked(context, privateUser)) {
                    return R.string.lock_private_space;
                }
            }
        }
        return R.string.unlock_private_space;
    }
}
