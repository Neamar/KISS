package fr.neamar.kiss.result;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.MultiAutoCompleteTextView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import fr.neamar.kiss.KissApplication;
import fr.neamar.kiss.MainActivity;
import fr.neamar.kiss.R;
import fr.neamar.kiss.adapter.RecordAdapter;
import fr.neamar.kiss.normalizer.StringNormalizer;
import fr.neamar.kiss.pojo.PojoWithTags;
import fr.neamar.kiss.ui.ListPopup;
import fr.neamar.kiss.utils.SpaceTokenizer;
import fr.neamar.kiss.utils.fuzzy.FuzzyScore;
import fr.neamar.kiss.utils.fuzzy.MatchInfo;

public abstract class ResultWithTags<T extends PojoWithTags> extends Result<T> {

    protected ResultWithTags(@NonNull T pojo) {
        super(pojo);
    }

    @Override
    protected void buildPopupMenu(Context context, ArrayAdapter<ListPopup.Item> adapter) {
        super.buildPopupMenu(context, adapter);

        adapter.add(new ListPopup.Item(context, R.string.menu_tags_edit));
    }


    @Override
    boolean popupMenuClickHandler(Context context, RecordAdapter parent, @StringRes int stringId, View parentView) {
        if (stringId == R.string.menu_tags_edit) {
            launchEditTagsDialog(context, parent, pojo);
            return true;
        }

        return super.popupMenuClickHandler(context, parent, stringId, parentView);
    }

    private void launchEditTagsDialog(final Context context, RecordAdapter parent, final T pojo) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context);
        builder.setTitle(context.getResources().getString(R.string.tags_add_title));

        // Create the tag dialog
        final View v = View.inflate(context, R.layout.tags_dialog, null);
        final MultiAutoCompleteTextView tagInput = v.findViewById(R.id.tag_input);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                android.R.layout.simple_dropdown_item_1line, KissApplication.getApplication(context).getDataHandler().getTagsHandler().getAllTagsAsArray());
        tagInput.setTokenizer(new SpaceTokenizer());
        tagInput.setText(pojo.getTags());

        tagInput.setAdapter(adapter);
        builder.setView(v);

        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            dialog.dismiss();
            // Refresh tags for given app
            pojo.setTags(tagInput.getText().toString());
            KissApplication.getApplication(context).getDataHandler().getTagsHandler().setTags(pojo.id, pojo.getTags());
            // Show toast message
            String msg = context.getResources().getString(R.string.tags_confirmation_added);
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
            // Tags are searchable: re-run the current search so results match the new tags
            if (context instanceof MainActivity) {
                ((MainActivity) context).updateSearchRecords();
            }
            setTranscriptModeAlwaysScroll(parent);
        });
        builder.setNegativeButton(android.R.string.cancel, (dialog, which) -> {
            dialog.cancel();
            setTranscriptModeAlwaysScroll(parent);
        });
        setTranscriptModeDisabled(parent);
        AlertDialog dialog = builder.create();
        dialog.show();
    }

    protected void displayTags(Context context, FuzzyScore fuzzyScore, TextView tagsView) {
        // Hide tags view if tags are empty
        if (TextUtils.isEmpty(pojo.getTags())) {
            tagsView.setVisibility(View.GONE);
            return;
        }
        int tag = pojo.bestMatchingTag(fuzzyScore);
        if (tag >= 0) {
            StringNormalizer.Result normalizedTag = pojo.getNormalizedTag(tag);
            MatchInfo matchInfo = fuzzyScore.match(normalizedTag.codePoints);
            displayHighlighted(pojo.getTags(), getMatchedSequences(matchInfo, normalizedTag, pojo.getTagOffset(tag)), tagsView, context);
        } else {
            tagsView.setText(pojo.getTags());
        }
        tagsView.setVisibility(tag >= 0 || isTagsVisible(context) ? View.VISIBLE : View.GONE);

    }
}
