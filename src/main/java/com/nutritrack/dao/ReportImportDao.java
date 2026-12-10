package com.nutritrack.dao;

import com.nutritrack.database.DatabaseConnection;
import com.nutritrack.model.ImportedConsumption;
import com.nutritrack.model.ReportImportResult;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.OptionalInt;

public class ReportImportDao {
    private final DatabaseConnection database;

    public ReportImportDao(DatabaseConnection database) {
        this.database = database;
    }

    public ReportImportResult importReport(long userId, String contentHash, String sourceName,
                                           List<ImportedConsumption> entries) throws SQLException {
        try (var connection = database.open()) {
            connection.setAutoCommit(false);
            try {
                OptionalInt previousImport = findImportedCount(connection, userId, contentHash);
                if (previousImport.isPresent()) {
                    connection.rollback();
                    return new ReportImportResult(previousImport.getAsInt(), true);
                }

                long importId = createImport(connection, userId, contentHash, sourceName, entries.size());
                createConsumptions(connection, userId, importId, entries);
                connection.commit();
                return new ReportImportResult(entries.size(), false);
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        } catch (SQLException exception) {
            if (exception.getErrorCode() == 1062 && wasImported(userId, contentHash)) {
                return new ReportImportResult(importedCount(userId, contentHash), true);
            }
            throw exception;
        }
    }

    private long createImport(java.sql.Connection connection, long userId, String contentHash,
                              String sourceName, int records) throws SQLException {
        String sql = "INSERT INTO report_imports (user_id, content_hash, source_name, records_imported) "
                + "VALUES (?, ?, ?, ?)";
        try (var statement = connection.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, userId);
            statement.setString(2, contentHash);
            statement.setString(3, sourceName);
            statement.setInt(4, records);
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Saving the report import did not return an ID.");
                }
                return keys.getLong(1);
            }
        }
    }

    private void createConsumptions(java.sql.Connection connection, long userId, long importId,
                                   List<ImportedConsumption> entries) throws SQLException {
        String sql = "INSERT INTO consumption_logs "
                + "(user_id, food_id, meal_category, quantity_grams, consumed_at, report_import_id) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (var statement = connection.prepareStatement(sql)) {
            for (ImportedConsumption entry : entries) {
                statement.setLong(1, userId);
                statement.setLong(2, entry.foodId());
                statement.setString(3, entry.mealCategory().name());
                statement.setBigDecimal(4, entry.quantityGrams());
                statement.setTimestamp(5, Timestamp.valueOf(entry.date().atTime(12, 0)));
                statement.setLong(6, importId);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private boolean wasImported(long userId, String contentHash) throws SQLException {
        try (var connection = database.open()) {
            return findImportedCount(connection, userId, contentHash).isPresent();
        }
    }

    private int importedCount(long userId, String contentHash) throws SQLException {
        try (var connection = database.open()) {
            return findImportedCount(connection, userId, contentHash).orElseThrow(
                    () -> new SQLException("The duplicate report import could not be found."));
        }
    }

    private OptionalInt findImportedCount(java.sql.Connection connection, long userId, String contentHash)
            throws SQLException {
        String sql = "SELECT records_imported FROM report_imports WHERE user_id = ? AND content_hash = ?";
        try (var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setString(2, contentHash);
            try (var result = statement.executeQuery()) {
                return result.next() ? OptionalInt.of(result.getInt("records_imported")) : OptionalInt.empty();
            }
        }
    }
}
