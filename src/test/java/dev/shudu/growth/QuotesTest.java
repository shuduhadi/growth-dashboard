package dev.shudu.growth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class QuotesTest {

    @Test
    void hasShortQuotesThatNeverRepeat() throws Exception {
        List<String> quotes = Files.readAllLines(Path.of("src/main/resources/public/quotes.js")).stream()
                .filter(line -> line.startsWith("  \""))
                .toList();

        assertTrue(quotes.size() >= 120);
        assertEquals(quotes.size(), new HashSet<>(quotes).size());
        assertTrue(quotes.stream().allMatch(quote -> quote.length() <= 70));
    }
}
