package fr.neamar.kiss.dataprovider.simpleprovider;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

public class SearchProviderTest {
	private static final Set<String> providers = new TreeSet<>(Arrays.asList(
			"DuckDuckGo|https://start.duckduckgo.com/?q=%s",
			"Google|https://encrypted.google.com/search?q=%s",
			"Google Maps|https://www.google.com/maps/search/?api=1&query=%s",
			"Go|https://pkg.go.dev/search?q=%s",
			"Maps|https://www.openstreetmap.org/search?query=%s"
	));

	@ParameterizedTest
	@MethodSource("providerUrlProvider")
	public void testGetProviderUrl(String name, String expectedUrl) {
		assertThat(SearchProvider.getProviderUrl(providers, name), is(expectedUrl));
	}

	private static Stream<Arguments> providerUrlProvider() {
		return Stream.of(
				Arguments.of("Google", "https://encrypted.google.com/search?q=%s"),
				Arguments.of("Google Maps", "https://www.google.com/maps/search/?api=1&query=%s"),
				// Name is the end of another provider's name
				Arguments.of("Maps", "https://www.openstreetmap.org/search?query=%s"),
				Arguments.of("Go", "https://pkg.go.dev/search?q=%s"),
				// Unknown provider
				Arguments.of("Bing", null),
				Arguments.of("Goo", null)
		);
	}
}
