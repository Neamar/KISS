package fr.neamar.kiss.result;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.provider.ContactsContract;
import android.util.Pair;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.text.BidiFormatter;
import androidx.core.text.TextDirectionHeuristicsCompat;

import java.util.Collections;
import java.util.List;

import fr.neamar.kiss.DataHandler;
import fr.neamar.kiss.KissApplication;
import fr.neamar.kiss.R;
import fr.neamar.kiss.adapter.RecordAdapter;
import fr.neamar.kiss.dataprovider.ContactsProvider;
import fr.neamar.kiss.icons.IconPack;
import fr.neamar.kiss.pojo.PhonePojo;
import fr.neamar.kiss.pojo.Pojo;
import fr.neamar.kiss.ui.ListPopup;
import fr.neamar.kiss.utils.fuzzy.FuzzyScore;

public class PhoneResult extends CallResult<PhonePojo> {

    PhoneResult(@NonNull PhonePojo pojo) {
        super(pojo);
    }

    @NonNull
    @Override
    public View display(Context context, View view, @NonNull ViewGroup parent, FuzzyScore fuzzyScore) {
        if (view == null)
            view = inflateFromId(context, R.layout.item_phone, parent);

        TextView phoneText = view.findViewById(R.id.item_phone_text);
        // keep the number left-to-right inside RTL sentences, or its digit groups get reversed
        String text = context.getString(R.string.ui_item_phone, BidiFormatter.getInstance().unicodeWrap(pojo.phone, TextDirectionHeuristicsCompat.LTR));
        int pos = text.indexOf(pojo.phone);
        int len = pojo.phone.length();
        displayHighlighted(text, Collections.singletonList(new Pair<>(pos, pos + len)), phoneText, context);

        setAsyncDrawable(view.findViewById(R.id.item_phone_icon), 0);

        return view;
    }

    @Override
    protected void buildPopupMenu(Context context, ArrayAdapter<ListPopup.Item> adapter) {
        super.buildPopupMenu(context, adapter);

        adapter.add(new ListPopup.Item(context, R.string.menu_phone_create));
        adapter.add(new ListPopup.Item(context, R.string.ui_item_contact_hint_message));
    }

    @Override
    protected boolean popupMenuClickHandler(Context context, RecordAdapter parent, int stringId, View parentView) {
        if (stringId == R.string.menu_phone_create) {// Create a new contact with this phone number
            Intent createIntent = new Intent(Intent.ACTION_INSERT);
            createIntent.setType(ContactsContract.Contacts.CONTENT_TYPE);
            createIntent.putExtra(ContactsContract.Intents.Insert.PHONE, pojo.phone);
            createIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(createIntent);
            return true;
        } else if (stringId == R.string.ui_item_contact_hint_message) {
            launchMessaging(context, null, pojo.phone);
            return true;
        }

        return super.popupMenuClickHandler(context, parent, stringId, parentView);
    }

    @Override
    public Drawable getDrawable(Context context) {
        return getThemedDrawable(context, pojo, R.drawable.ic_phone);
    }

    @Override
    protected void doLaunch(Context context, View v) {
        launchCall(context, v, pojo.phone);
    }

    @NonNull
    @Override
    protected Pojo getPojoForRecordLaunch(Context context) {
        // search for existing contacts
        DataHandler dataHandler = KissApplication.getApplication(context).getDataHandler();
        ContactsProvider contactsProvider = dataHandler.getContactsProvider();
        if (contactsProvider != null) {
            List<Pojo> pojos = contactsProvider.findByPhone(pojo.phone);
            if (!pojos.isEmpty()) {
                return pojos.get(0);
            }
        }
        return super.getPojoForRecordLaunch(context);
    }

    @Override
    protected boolean isAllowedAsFavorite() {
        return true;
    }

    @Override
    protected boolean canRemoveFromHistory(Context context) {
        return true;
    }

    @Override
    protected boolean canHaveCustomIcon(Context context, IconPack iconPack) {
        return true;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean makeThemedIcon() {
        return true;
    }
}
