package fr.neamar.kiss.dataprovider.simpleprovider;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import fr.neamar.kiss.DataHandler;
import fr.neamar.kiss.KissApplication;
import fr.neamar.kiss.dataprovider.ContactsProvider;
import fr.neamar.kiss.normalizer.PhoneNormalizer;
import fr.neamar.kiss.normalizer.StringNormalizer;
import fr.neamar.kiss.pojo.PhonePojo;
import fr.neamar.kiss.pojo.Pojo;
import fr.neamar.kiss.searcher.Searcher;
import fr.neamar.kiss.utils.PhoneUtils;

public class PhoneProvider extends SimpleProvider<PhonePojo> {
    private static final String PHONE_SCHEME = "phone://";

    private final boolean deviceIsPhone;
    private final Context context;
    private final SharedPreferences prefs;

    public PhoneProvider(Context context) {
        this.context = context;
        this.prefs = PreferenceManager.getDefaultSharedPreferences(context);
        PackageManager pm = context.getPackageManager();
        deviceIsPhone = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
    }

    @Override
    public void requestResults(String query, Searcher searcher) {
        // Append an item only if query looks like a phone number and device has phone capabilities
        if (deviceIsPhone && prefs.getBoolean("enable-phone", true) && PhoneUtils.isPhoneNumber(query)) {
            searcher.addResult(getResult(query, true));
        }
    }

    @Override
    public boolean mayFindById(String id) {
        return id.startsWith(PHONE_SCHEME);
    }

    @Override
    @Nullable
    public Pojo findById(String id) {
        String phoneNumber = id.replaceFirst(Pattern.quote(PHONE_SCHEME), "");
        if (!PhoneUtils.isPhoneNumber(phoneNumber)) {
            return null;
        }
        return getResult(phoneNumber, false);
    }

    @NonNull
    public List<Pojo> findByPhone(String phoneNumber) {
        if (!PhoneUtils.isPhoneNumber(phoneNumber)) {
            return Collections.emptyList();
        }
        // search for existing contacts first
        DataHandler dataHandler = KissApplication.getApplication(context).getDataHandler();
        ContactsProvider contactsProvider = dataHandler.getContactsProvider();
        if (contactsProvider != null) {
            List<Pojo> pojos = contactsProvider.findByPhone(phoneNumber);
            if (!pojos.isEmpty()) {
                return pojos;
            }
        }
        // return generic phone pojo
        return Collections.singletonList(getResult(phoneNumber, false));
    }

    /**
     * @param phoneNumber phone number to use in the result
     * @param fromSearch  true when we're running a search, in which case we're guaranteed to only have one result. Since we don't want this result to be animated in the adapter, set a constant id.
     * @return a result that may have a fake id.
     */
    private PhonePojo getResult(String phoneNumber, boolean fromSearch) {
        PhoneUtils phoneUtils = new PhoneUtils(context);
        String formattedPhone = phoneUtils.format(phoneNumber);
        StringNormalizer.Result normalizedPhone = PhoneNormalizer.normalizeWithResult(phoneNumber);

        // Normalizing drops * and #, which would turn service codes like *111# into a plain number
        boolean isServiceCode = phoneNumber.contains("*") || phoneNumber.contains("#");
        String historyId = PHONE_SCHEME + (isServiceCode ? phoneNumber.replace(" ", "") : normalizedPhone.toString());
        String searchId = PHONE_SCHEME + "search";
        String id = fromSearch ? searchId : historyId;
        PhonePojo pojo = new PhonePojo(id, historyId, formattedPhone, searchId);

        String phoneNumberAfterFirstCharacter = formattedPhone.substring(1);
        if (!phoneNumberAfterFirstCharacter.contains("*") && !phoneNumberAfterFirstCharacter.contains("+")) {
            // No * and no + (except maybe as a first character), likely to be a phone number and not a Calculator expression
            pojo.relevance = 20;
        } else {
            // Query may be a phone number or a calculator expression, more likely to be an expression
            // Calculator expressions have a relevance of 19, so use something lower
            pojo.relevance = 15;
        }
        pojo.setName(formattedPhone, false);
        return pojo;
    }
}
