package fr.neamar.kiss.dataprovider.simpleprovider;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.OptionalInt;

class TimerProviderTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "10s|10",
            "5m|300",
            "1h 30m|5400",
            "1h2m3s|3723",
            "1.5h|5400",
            ".5m|30",
            // Decimal comma
            "1,5h|5400",
            ",5m|30",
            "1,5h 2.5m|5550",
    })
    void testDuration(String query, int expectedSeconds) {
        assertThat(TimerProvider.getTimerDurationSeconds(query), is(OptionalInt.of(expectedSeconds)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "5", "1,5", "h", ",h", "0m", "1,000,5h", "1,2.3h", "5m of music"})
    void testNotATimer(String query) {
        assertThat(TimerProvider.getTimerDurationSeconds(query), is(OptionalInt.empty()));
    }
}
