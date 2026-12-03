package fr.neamar.kiss.normalizer;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

public class PhoneNormalizerTest {

    @ParameterizedTest
    @MethodSource("testProvider")
    public void testNormalization(String phoneNumber, String normalizedQuery) {
        StringNormalizer.Result queryNormalized = PhoneNormalizer.normalizeWithResult(phoneNumber);
        assertThat(queryNormalized, notNullValue());
        assertThat(queryNormalized.toString(), equalTo(normalizedQuery));
    }

    private static Stream<Arguments> testProvider() {
        return Stream.of(
                Arguments.of(" *#*#0 00 0#* #*", "*#*#0000#*#*"),
                Arguments.of("-1 2+3 4", "1234"),
                Arguments.of("+1 2-3 4", "+1234"),
                Arguments.of("111*0123456#", "111*0123456#")
        );
    }


}
