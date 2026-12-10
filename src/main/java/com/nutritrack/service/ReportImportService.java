package com.nutritrack.service;

import com.nutritrack.dao.ReportImportDao;
import com.nutritrack.model.Food;
import com.nutritrack.model.ImportedConsumption;
import com.nutritrack.model.MealCategory;
import com.nutritrack.model.ReportImportResult;
import com.nutritrack.util.CsvParser;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ReportImportService {
    private final FoodService foods;
    private final ReportImportDao imports;

    public ReportImportService(FoodService foods, ReportImportDao imports) {
        this.foods = foods;
        this.imports = imports;
    }

    public ReportImportResult importReport(long userId, String fileName, String csv) throws SQLException {
        if (csv == null || csv.isBlank()) {
            throw new IllegalArgumentException("Choose a non-empty NutriTrack report CSV.");
        }
        List<List<String>> rows = CsvParser.parse(csv);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("CSV file is empty.");
        }
        Map<String, Integer> columns = columnIndexes(rows.get(0));
        List<Food> availableFoods = foods.all();
        Map<Long, Food> foodsById = new HashMap<>();
        Map<String, List<Food>> foodsByName = new HashMap<>();
        for (Food food : availableFoods) {
            foodsById.put(food.id(), food);
            foodsByName.computeIfAbsent(food.name().toLowerCase(Locale.ROOT), ignored -> new ArrayList<>())
                    .add(food);
        }

        List<ImportedConsumption> entries = new ArrayList<>();
        for (int rowIndex = 1; rowIndex < rows.size(); rowIndex++) {
            List<String> row = rows.get(rowIndex);
            if (row.isEmpty() || row.stream().allMatch(String::isBlank)) {
                continue;
            }
            String first = row.get(0).trim();
            if (first.equalsIgnoreCase("TOTAL") || first.equalsIgnoreCase("TARGET")) {
                continue;
            }
            entries.add(parseEntry(row, rowIndex + 1, columns, foodsById, foodsByName));
        }
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("CSV contains no food consumption rows.");
        }

        String hash = sha256(csv);
        return imports.importReport(userId, cleanFileName(fileName), hash, entries);
    }

    private ImportedConsumption parseEntry(List<String> row, int rowNumber, Map<String, Integer> columns,
                                           Map<Long, Food> foodsById, Map<String, List<Food>> foodsByName) {
        String dateValue = value(row, columns.get("date"), rowNumber, "Date");
        LocalDate date;
        try {
            date = LocalDate.parse(dateValue);
        } catch (DateTimeParseException exception) {
            throw rowError(rowNumber, "Date must use YYYY-MM-DD format.");
        }

        String mealValue = value(row, columns.get("meal"), rowNumber, "Meal");
        MealCategory meal;
        try {
            meal = MealCategory.valueOf(mealValue.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw rowError(rowNumber, "Meal must be breakfast, lunch, dinner, or snacks.");
        }

        Food food = findFood(row, rowNumber, columns, foodsById, foodsByName);
        BigDecimal quantity;
        try {
            quantity = new BigDecimal(value(row, columns.get("quantity (g)"), rowNumber, "Quantity (g)"));
        } catch (NumberFormatException exception) {
            throw rowError(rowNumber, "Quantity must be a number.");
        }
        if (quantity.signum() <= 0) {
            throw rowError(rowNumber, "Quantity must be greater than zero.");
        }
        return new ImportedConsumption(date, food.id(), meal, quantity);
    }

    private Food findFood(List<String> row, int rowNumber, Map<String, Integer> columns,
                          Map<Long, Food> foodsById, Map<String, List<Food>> foodsByName) {
        Integer idColumn = columns.get("food id");
        if (idColumn != null && idColumn < row.size() && !row.get(idColumn).isBlank()) {
            try {
                Food food = foodsById.get(Long.parseLong(row.get(idColumn).trim()));
                if (food != null) {
                    return food;
                }
            } catch (NumberFormatException exception) {
                throw rowError(rowNumber, "Food ID must be a whole number.");
            }
            throw rowError(rowNumber, "Food ID does not match an active food.");
        }

        String name = value(row, columns.get("food"), rowNumber, "Food");
        List<Food> matches = foodsByName.getOrDefault(name.toLowerCase(Locale.ROOT), List.of());
        if (matches.isEmpty()) {
            throw rowError(rowNumber, "No active food matches \"" + name + "\".");
        }
        if (matches.size() > 1) {
            throw rowError(rowNumber, "Food name \"" + name + "\" is ambiguous; use a current NutriTrack export.");
        }
        return matches.get(0);
    }

    private Map<String, Integer> columnIndexes(List<String> header) {
        Map<String, Integer> columns = new HashMap<>();
        for (int index = 0; index < header.size(); index++) {
            String heading = header.get(index).replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT);
            columns.put(heading, index);
        }
        for (String required : List.of("date", "food", "meal", "quantity (g)")) {
            if (!columns.containsKey(required)) {
                throw new IllegalArgumentException("CSV is not a NutriTrack report: missing " + required + " column.");
            }
        }
        return columns;
    }

    private String value(List<String> row, int index, int rowNumber, String label) {
        if (index < 0 || index >= row.size() || row.get(index).isBlank()) {
            throw rowError(rowNumber, label + " is required.");
        }
        return row.get(index).trim();
    }

    private IllegalArgumentException rowError(int rowNumber, String message) {
        return new IllegalArgumentException("CSV row " + rowNumber + ": " + message);
    }

    private String sha256(String csv) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(csv.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private String cleanFileName(String fileName) {
        String name = fileName == null ? "" : fileName.replace('\\', '/');
        int separator = name.lastIndexOf('/');
        if (separator >= 0) {
            name = name.substring(separator + 1);
        }
        name = name.trim();
        if (name.isEmpty()) {
            return "import.csv";
        }
        return name.length() <= 255 ? name : name.substring(name.length() - 255);
    }
}
