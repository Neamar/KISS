package fr.neamar.kiss.dataprovider;

import android.database.ContentObserver;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import fr.neamar.kiss.loader.LoadContactsPojos;
import fr.neamar.kiss.normalizer.PhoneNormalizer;
import fr.neamar.kiss.normalizer.StringNormalizer;
import fr.neamar.kiss.pojo.ContactsPojo;
import fr.neamar.kiss.pojo.NameComparator;
import fr.neamar.kiss.pojo.Pojo;
import fr.neamar.kiss.searcher.Searcher;
import fr.neamar.kiss.utils.Log;
import fr.neamar.kiss.utils.Permission;
import fr.neamar.kiss.utils.PhoneUtils;
import fr.neamar.kiss.utils.fuzzy.FuzzyScore;
import fr.neamar.kiss.utils.fuzzy.MatchInfo;

public class ContactsProvider extends Provider<ContactsPojo> {
    protected static final String TAG = ContactsProvider.class.getSimpleName();
    // Main thread: reload() and loadOver() share the provider state without locks
    private final ContentObserver cObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {

        @Override
        public void onChange(boolean selfChange) {
            onChange(selfChange, null);
        }

        @Override
        public void onChange(boolean selfChange, @Nullable Uri uri) {
            onChange(selfChange, uri, 0);
        }

        @Override
        public void onChange(boolean selfChange, @Nullable Uri uri, int flags) {
            onChange(selfChange, Collections.singletonList(uri), flags);
        }

        @Override
        public void onChange(boolean selfChange, @NonNull Collection<Uri> uris, int flags) {
            //reload contacts
            Log.v(TAG, "Contacts changed, reloading provider: " + uris + ", flags: " + flags);
            reload();
        }
    };

    @Override
    public void reload(ReloadFilter filter) {
        super.reload(filter);
        this.initialize(new LoadContactsPojos(this, filter));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (isRestrictedMode()) {
            return;
        }
        // register content observer if we have permission
        if (Permission.checkPermission(this, Permission.PERMISSION_READ_CONTACTS)) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    getContentResolver().registerContentObserver(ContactsContract.Contacts.ENTERPRISE_CONTENT_URI, false, cObserver);
                } else {
                    getContentResolver().registerContentObserver(ContactsContract.Contacts.CONTENT_URI, false, cObserver);
                }
            } catch (SecurityException e) {
                // contacts ContentProvider missing or disabled on this device
                Log.w(TAG, "Unable to register contacts observer", e);
            }
        } else {
            Permission.askPermission(Permission.PERMISSION_READ_CONTACTS, new Permission.PermissionResultListener() {
                @Override
                public void onGranted() {
                    // Great! Reload the contact provider. We're done :)
                    reload();
                }
            });
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        //deregister content observer
        getContentResolver().unregisterContentObserver(cObserver);
    }

    @Override
    public void requestResults(String query, Searcher searcher) {
        StringNormalizer.Result queryNormalized = StringNormalizer.normalizeWithResult(query, false);

        if (queryNormalized.codePoints.length == 0) {
            return;
        }

        FuzzyScore fuzzyScore = new FuzzyScore(queryNormalized.codePoints, false);

        // use different normalization for phone numbers
        FuzzyScore phoneFuzzyScore = null;
        if (PhoneUtils.isPhoneNumber(queryNormalized.toString())) {
            StringNormalizer.Result phoneQueryNormalized = PhoneNormalizer.normalizeWithResult(query);
            phoneFuzzyScore = new FuzzyScore(phoneQueryNormalized.codePoints, false);
        }

        for (ContactsPojo pojo : getPojos()) {
            MatchInfo matchInfo;
            boolean match = false;

            if (pojo.normalizedName != null) {
                matchInfo = fuzzyScore.match(pojo.normalizedName.codePoints);
                match = pojo.updateMatchingRelevance(matchInfo, match);
            }

            // Match also for alternative name, see https://developer.android.com/reference/android/provider/ContactsContract.ContactNameColumns#DISPLAY_NAME_ALTERNATIVE
            // This may result in better match but eventually some missing highlighting
            if (pojo.normalizedNameAlternative != null) {
                matchInfo = fuzzyScore.match(pojo.normalizedNameAlternative.codePoints);
                match = pojo.updateMatchingRelevance(matchInfo, match);
            }

            // Match also for phonetic name
            // This may result in better match but eventually some missing highlighting
            if (pojo.normalizedPhoneticName != null) {
                matchInfo = fuzzyScore.match(pojo.normalizedPhoneticName.codePoints);
                match = pojo.updateMatchingRelevance(matchInfo, match);
            }

            if (pojo.normalizedNickname != null) {
                matchInfo = fuzzyScore.match(pojo.normalizedNickname.codePoints);
                match = pojo.updateMatchingRelevance(matchInfo, match);
            }

            if (!match && phoneFuzzyScore != null && queryNormalized.length() > 2) {
                // search for the phone number
                for (StringNormalizer.Result normalizedPhone : pojo.getAllNormalizedPhoneNumbers()) {
                    matchInfo = phoneFuzzyScore.match(normalizedPhone.codePoints);
                    match = pojo.updateMatchingRelevance(matchInfo, match);
                }
            }

            if (!match && queryNormalized.length() > 2 && pojo.normalizedPhone == null && pojo.getContactData() != null && pojo.getContactData().getNormalizedIdentifier() != null) {
                // search for IM identifier of contacts without phone number
                matchInfo = fuzzyScore.match(pojo.getContactData().getNormalizedIdentifier().codePoints);
                match = pojo.updateMatchingRelevance(matchInfo, match);
            }

            if (match) {
                if (pojo.starred) {
                    pojo.relevance += 40;
                }

                if (!searcher.addResult(pojo))
                    return;
            }
        }
    }

    /**
     * Find a ContactsPojo from a phoneNumber
     * If many contacts match, the one most often contacted will be returned
     *
     * @param phoneNumber phone number to find (will be normalized)
     * @return a ContactsPojo, or null.
     */
    @NonNull
    public List<Pojo> findByPhone(String phoneNumber) {
        StringNormalizer.Result simplifiedPhoneNumber = PhoneNormalizer.normalizeWithResult(phoneNumber);

        Comparator<ContactsPojo> comparator = Comparator.comparing(this::isEnterpriseContactId) // non enterprise first
                .thenComparing(contactsPojo -> !contactsPojo.starred) // starred first
                .thenComparing(contactsPojo -> !contactsPojo.primary) // primary first
                .thenComparing(new NameComparator()); // by name

        PhoneUtils phoneUtils = new PhoneUtils(this);
        return getPojos().stream()
                .filter(pojo -> pojo.getAllNormalizedPhoneNumbers()
                        .stream()
                        .anyMatch(normalizedPhone -> phoneUtils.areSamePhoneNumber(normalizedPhone, simplifiedPhoneNumber)))
                .sorted(comparator)
                .collect(Collectors.toList());
    }

    private boolean isEnterpriseContactId(ContactsPojo contactsPojo) {
        return ContactsContract.Contacts.isEnterpriseContactId(contactsPojo.getContactId());
    }
}
