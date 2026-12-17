# NutriTrack

A Java 21 food management and daily nutrition tracker with a console menu and browser app, using MySQL and JDBC.

## Requirements

- JDK 21
- Maven 3.9+
- MySQL 8+

## Database setup

Run `database/schema.sql` with a MySQL account that can create a database and tables. This creates the tables and seeds a starter database of common foods. For an existing installation, back up the database and run migrations `001_advanced_food_database.sql` through `009_diet_plan_completion_logs.sql` once each, in order. Then run `database/schema.sql` to add any missing starter foods. These migrations alter existing records and add tables/columns/indexes; they do not rebuild the table or add duplicate seed foods. Configure the application using:

| Environment variable | Default |
| --- | --- |
| `NUTRITRACK_DB_URL` | `jdbc:mysql://localhost:3306/nutritrack` |
| `NUTRITRACK_DB_USER` | `root` |
| `NUTRITRACK_DB_PASSWORD` | empty |

Set a non-empty database password in your local environment; credentials are not stored in source code.

## Run and test

```shell
mvn test
mvn exec:java
```

## Browser app

After setting up the database and environment variables above, start the browser app with:

```shell
mvn exec:java "-Dexec.mainClass=com.nutritrack.WebMain"
```

Open `http://127.0.0.1:8080`. The browser app includes registration/login; food listing, ID/name search, advanced filters, sorting, add/update/soft-delete; serving-size meal logging; daily nutrition and water goals, progress, meal analytics, and insights; food and water histories; CSV report import/export; and weekly/monthly analytics. Users can save an optional adult health profile to view estimated BMI, BMR, TDEE, and personalized nutrition targets, receive food suggestions filtered by dietary preference, and track weight changes. Dashboard alerts flag target overages and water progress. Health calculations are estimates, not medical advice. CSV import accepts NutriTrack report exports and skips an identical file already imported by the same user. Change the local server port with `NUTRITRACK_WEB_PORT`. The existing console app remains available with `mvn exec:java`.

The first menu supports account registration and login. After login, advanced food search combines name, category, minimum protein, maximum calories, and serving-size filters. Protein and calorie limits are entered per 100 grams; a serving-size filter returns only foods with that configured size and displays the selected portion's nutrition. Categories include Fruits, Vegetables, Dairy, Grains, Protein, Fast Food, and Beverages. Nutrition values are stored per 100 grams as the reference; serving sizes convert cup, piece, or serving weights to grams before calculating logged nutrition. Serving options are shown only when their weights are known. Nutrient and serving weights for generic foods are reference estimates; recipes, preparation, brands, and actual portion sizes can vary. Food records referenced by consumption history cannot be deleted because of the database foreign key.

The daily report shows target progress with console bars, remaining amounts, achieved/exceeded status, meal-wise calorie and macro totals, and a short progress insight. Bars cap at 100%; percentages can exceed 100%. Zero or unset targets are shown as unavailable. The report can show past dates in `YYYY-MM-DD` format; press Enter for today.

Passwords are stored as salted PBKDF2 hashes. JDBC statements use parameters and resources use try-with-resources.

## CA-4 personalized health and analytics

The browser app's Health section saves an optional adult profile (18+) with height, weight, sex for the BMR equation, activity level, dietary preference, and weight goal. It displays BMI classification and estimated BMR/TDEE, plus suggested calorie and macro targets. The My Diet Plan section creates a personalized Monday-to-Sunday schedule with breakfast, lunch, dinner, and snacks using active foods in the library and the saved dietary preference. Meal calories and macros are estimated from suggested portions; marking a planned meal complete logs its foods and portions to daily progress and the plate for that date, and undoing completion removes those generated log entries. Users can compare planned daily nutrition with logged intake and regenerate after profile changes. Weight-loss, weight-gain, maintenance, and muscle-gain goals are supported. Applying health suggestions to daily targets is explicit and does not overwrite custom targets unless selected. Estimates, portions, and food suggestions are informational, not medical advice.

The dashboard displays calorie, carbohydrate, and fat over-target alerts, an end-of-day protein shortfall alert, water progress nudges, and a goal-achievement message. The Analytics section shows weekly or monthly calorie trends, daily macro and water totals, goal achievement percentage, and weight entries recorded when the saved profile weight changes. Food suggestions use simple nutrition thresholds and exclude broad food categories based on the saved dietary preference.

## CA-3 implementation and test checklist

- User registration and login; food create/read/search/update/delete.
- Consumption records associate a user, food, meal category, quantity, and timestamp.
- Daily calories and macros are calculated from the food's per-100g values; targets include remaining intake.
- `mvn test` verifies the 150g rice example calculation.
- For a database-backed walkthrough, create an account, add a food with per-100g nutrition, log a quantity, inspect the daily report, set targets, and export the report.
- The logged-in menu includes water intake, consumption history, custom low-calorie filtering, and sorting by calories, protein, or carbohydrates.
<!-- ##evaluation -->