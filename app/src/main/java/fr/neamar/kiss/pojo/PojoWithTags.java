package fr.neamar.kiss.pojo;

import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import fr.neamar.kiss.normalizer.StringNormalizer;
import fr.neamar.kiss.utils.fuzzy.FuzzyScore;
import fr.neamar.kiss.utils.fuzzy.MatchInfo;

public class PojoWithTags extends Pojo {
    private static final Pattern TAG = Pattern.compile("\\S+");
    private static final StringNormalizer.Result[] NO_TAGS = new StringNormalizer.Result[0];

    // each tag normalized on its own, for faster search: a query must match within a single tag
    private StringNormalizer.Result[] normalizedTags = NO_TAGS;
    // start of each tag in tags, to highlight it
    private int[] tagOffsets = new int[0];
    // Tags assigned to this pojo
    private String tags = "";

    PojoWithTags(String id) {
        super(id);
    }

    public String getTags() {
        return tags;
    }

    public StringNormalizer.Result getNormalizedTag(int index) {
        return normalizedTags[index];
    }

    public int getTagOffset(int index) {
        return tagOffsets[index];
    }

    public void setTags(String tags) {
        if (!TextUtils.isEmpty(tags)) {
            // Set the actual user-friendly name
            this.tags = tags.trim().toLowerCase(Locale.getDefault());
            List<StringNormalizer.Result> normalized = new ArrayList<>();
            List<Integer> offsets = new ArrayList<>();
            Matcher matcher = TAG.matcher(this.tags);
            while (matcher.find()) {
                normalized.add(StringNormalizer.normalizeWithResult(matcher.group(), false));
                offsets.add(matcher.start());
            }
            normalizedTags = normalized.toArray(NO_TAGS);
            tagOffsets = new int[offsets.size()];
            for (int i = 0; i < tagOffsets.length; i++) {
                tagOffsets[i] = offsets.get(i);
            }
        } else {
            this.tags = null;
            normalizedTags = NO_TAGS;
            tagOffsets = new int[0];
        }
    }

    /**
     * Raise relevance to the best score among tags, each tag matched on its own.
     */
    public boolean updateTagsMatchingRelevance(FuzzyScore fuzzyScore, boolean matched) {
        for (StringNormalizer.Result tag : normalizedTags) {
            matched = updateMatchingRelevance(fuzzyScore.match(tag.codePoints), matched);
        }
        return matched;
    }

    /**
     * @return index of the tag matching the query best, -1 if none matches
     */
    public int bestMatchingTag(FuzzyScore fuzzyScore) {
        int best = -1;
        int bestScore = 0;
        for (int i = 0; i < normalizedTags.length; i++) {
            // FuzzyScore reuses its MatchInfo, so keep the score rather than the object
            MatchInfo matchInfo = fuzzyScore.match(normalizedTags[i].codePoints);
            if (matchInfo.match && (best < 0 || matchInfo.score > bestScore)) {
                best = i;
                bestScore = matchInfo.score;
            }
        }
        return best;
    }
}
