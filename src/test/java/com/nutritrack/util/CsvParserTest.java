package com.nutritrack.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CsvParserTest {
    @Test
    void parsesQuotedCommasEscapedQuotesAndNewlines() {
        String csv = "Name,Notes\r\n\"Apple, raw\",\"Said \"\"fresh\"\"\n today\"\r\n";

        assertEquals(List.of(
                List.of("Name", "Notes"),
                List.of("Apple, raw", "Said \"fresh\"\n today")
        ), CsvParser.parse(csv));
    }

    @Test
    void rejectsUnclosedQuotedField() {
        assertThrows(IllegalArgumentException.class, () -> CsvParser.parse("Food,Meal\n\"Rice,BREAKFAST"));
    }
}
