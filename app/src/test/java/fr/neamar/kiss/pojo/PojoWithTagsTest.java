package fr.neamar.kiss.pojo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import fr.neamar.kiss.normalizer.StringNormalizer;
import fr.neamar.kiss.utils.fuzzy.FuzzyScore;

class PojoWithTagsTest {

    @ParameterizedTest
    @CsvSource({
            "coa, 0",
            "ope, 1",
            "rel, 2",
            // a query must not span two tags
            "coaope, -1",
            "sp, -1",
    })
    void matchesEachTagOnItsOwn(String query, int expectedTag) {
        PojoWithTags pojo = new PojoWithTags("id");
        pojo.setTags("Contacts  people relations");

        FuzzyScore fuzzyScore = new FuzzyScore(StringNormalizer.normalizeWithResult(query, false).codePoints, true);
        assertEquals(expectedTag, pojo.bestMatchingTag(fuzzyScore));
        assertEquals(expectedTag >= 0, pojo.updateTagsMatchingRelevance(fuzzyScore, false));
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "1, 10", "2, 17"})
    void keepsTagOffsets(int tag, int offset) {
        PojoWithTags pojo = new PojoWithTags("id");
        pojo.setTags(" contacts  people relations ");
        assertEquals(offset, pojo.getTagOffset(tag));
    }
}
