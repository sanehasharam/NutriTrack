package com.nutritrack.util;

import java.util.ArrayList;
import java.util.List;

public final class CsvParser {
    private CsvParser() {
    }

    public static List<List<String>> parse(String csv) {
        if (csv == null || csv.isEmpty()) {
            return List.of();
        }
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean afterClosingQuote = false;

        for (int index = 0; index < csv.length(); index++) {
            char character = csv.charAt(index);
            if (quoted) {
                if (character == '"') {
                    if (index + 1 < csv.length() && csv.charAt(index + 1) == '"') {
                        field.append('"');
                        index++;
                    } else {
                        quoted = false;
                        afterClosingQuote = true;
                    }
                } else {
                    field.append(character);
                }
                continue;
            }

            if (character == ',') {
                row.add(field.toString());
                field.setLength(0);
                afterClosingQuote = false;
            } else if (character == '\n' || character == '\r') {
                row.add(field.toString());
                rows.add(List.copyOf(row));
                row.clear();
                field.setLength(0);
                afterClosingQuote = false;
                if (character == '\r' && index + 1 < csv.length() && csv.charAt(index + 1) == '\n') {
                    index++;
                }
            } else if (character == '"' && field.isEmpty() && !afterClosingQuote) {
                quoted = true;
            } else if (afterClosingQuote && Character.isWhitespace(character)) {
                continue;
            } else if (afterClosingQuote) {
                throw new IllegalArgumentException("Unexpected character after a quoted CSV field.");
            } else {
                field.append(character);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("CSV contains an unclosed quoted field.");
        }
        if (!field.isEmpty() || !row.isEmpty() || afterClosingQuote) {
            row.add(field.toString());
            rows.add(List.copyOf(row));
        }
        return List.copyOf(rows);
    }
}
