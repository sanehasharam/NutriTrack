package com.nutritrack.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nutritrack.model.Consumption;
import com.nutritrack.model.ActivityLevel;
import com.nutritrack.model.AnalyticsReport;
import com.nutritrack.model.BiologicalSex;
import com.nutritrack.model.DailyAnalytics;
import com.nutritrack.model.DietPlanItem;
import com.nutritrack.model.DietPlanMeal;
import com.nutritrack.model.DietaryPreference;
import com.nutritrack.model.Food;
import com.nutritrack.model.FoodCategory;
import com.nutritrack.model.HealthProfile;
import com.nutritrack.model.MealCategory;
import com.nutritrack.model.NutritionSummary;
import com.nutritrack.model.NutritionTarget;
import com.nutritrack.model.ServingSize;
import com.nutritrack.model.User;
import com.nutritrack.model.WeightGoal;
import com.nutritrack.model.WaterIntake;
import com.nutritrack.model.WeightEntry;
import com.nutritrack.service.AnalyticsService;
import com.nutritrack.service.FoodService;
import com.nutritrack.service.HealthProfileService;
import com.nutritrack.service.NutritionAlertService;
import com.nutritrack.service.NutritionService;
import com.nutritrack.service.ReportImportService;
import com.nutritrack.service.UserService;
import com.nutritrack.service.WeeklyDietPlanService;
import com.nutritrack.util.CsvExporter;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

public final class WebServer {
    private static final String SESSION_COOKIE = "NUTRITRACK_SESSION";
    private static final long SESSION_LIFETIME_MILLIS = 12 * 60 * 60 * 1000L;
    private static final int MAX_REQUEST_BYTES = 1_048_576;
    private static final int MAX_CSV_BYTES = 5_242_880;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final UserService users;
    private final FoodService foods;
    private final NutritionService nutrition;
    private final ReportImportService reportImports;
    private final HealthProfileService healthProfiles;
    private final AnalyticsService analytics;
    private final WeeklyDietPlanService dietPlans;
    private final NutritionAlertService nutritionAlerts = new NutritionAlertService();
    private final int port;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();
    private HttpServer server;

    public WebServer(UserService users, FoodService foods, NutritionService nutrition,
                     ReportImportService reportImports, HealthProfileService healthProfiles,
                     AnalyticsService analytics, WeeklyDietPlanService dietPlans, int port) {
        this.users = users;
        this.foods = foods;
        this.nutrition = nutrition;
        this.reportImports = reportImports;
        this.healthProfiles = healthProfiles;
        this.analytics = analytics;
        this.dietPlans = dietPlans;
        this.port = port;
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("NutriTrack web app is available at http://127.0.0.1:" + port);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            if (exchange.getRequestURI().getPath().startsWith("/api/")) {
                handleApi(exchange);
            } else {
                serveStatic(exchange);
            }
        } catch (UnauthorizedException exception) {
            sendJson(exchange, 401, Map.of("error", exception.getMessage()));
        } catch (IllegalArgumentException exception) {
            sendJson(exchange, 400, Map.of("error", exception.getMessage()));
        } catch (SQLException exception) {
            exception.printStackTrace(System.err);
            sendJson(exchange, 500, Map.of("error", "The request could not be completed."));
        } catch (Exception exception) {
            exception.printStackTrace(System.err);
            sendJson(exchange, 500, Map.of("error", "The request could not be completed."));
        } finally {
            exchange.close();
        }
    }

    private void handleApi(HttpExchange exchange) throws IOException, SQLException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();

        if (path.equals("/api/register") && method.equals("POST")) {
            JsonNode body = readJson(exchange);
            User user = users.register(text(body, "name"), text(body, "email"),
                    text(body, "password").toCharArray());
            createSession(exchange, user);
            sendJson(exchange, 201, userView(user));
            return;
        }
        if (path.equals("/api/login") && method.equals("POST")) {
            JsonNode body = readJson(exchange);
            User user = users.login(text(body, "email"), text(body, "password").toCharArray())
                    .orElseThrow(() -> new UnauthorizedException("Email or password is incorrect."));
            createSession(exchange, user);
            sendJson(exchange, 200, userView(user));
            return;
        }
        if (path.equals("/api/logout") && method.equals("POST")) {
            String token = cookie(exchange, SESSION_COOKIE);
            if (token != null) {
                sessions.remove(token);
            }
            exchange.getResponseHeaders().add("Set-Cookie",
                    SESSION_COOKIE + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0");
            sendJson(exchange, 200, Map.of("ok", true));
            return;
        }

        User user = authenticatedUser(exchange);
        if (path.equals("/api/me") && method.equals("GET")) {
            sendJson(exchange, 200, userView(user));
        } else if (path.equals("/api/foods") && method.equals("GET")) {
            sendJson(exchange, 200, searchFoods(exchange));
        } else if (path.equals("/api/foods") && method.equals("POST")) {
            JsonNode body = readJson(exchange);
            Food created = addFood(body);
            sendJson(exchange, 201, created);
        } else if (path.matches("/api/foods/\\d+") && method.equals("PUT")) {
            long id = foodId(path);
            JsonNode body = readJson(exchange);
            boolean updated = foods.update(id, text(body, "name"), text(body, "category"),
                    decimal(body, "caloriesPer100g"), decimal(body, "proteinPer100g"),
                    decimal(body, "carbohydratesPer100g"), decimal(body, "fatPer100g"),
                    optionalDecimal(body, "cupGrams"), optionalDecimal(body, "pieceGrams"),
                    optionalDecimal(body, "servingGrams"));
            if (!updated) {
                throw new IllegalArgumentException("No active food found with ID " + id + ".");
            }
            sendJson(exchange, 200, foods.findById(id));
        } else if (path.matches("/api/foods/\\d+") && method.equals("DELETE")) {
            try {
                boolean deleted = foods.delete(foodId(path));
                if (!deleted) {
                    throw new IllegalArgumentException("No active food found with that ID.");
                }
                sendJson(exchange, 200, Map.of("deleted", true));
            } catch (SQLException exception) {
                if ("23000".equals(exception.getSQLState())) {
                    sendJson(exchange, 409, Map.of("error",
                            "This food is in consumption history and cannot be deleted."));
                } else {
                    throw exception;
                }
            }
        } else if (path.equals("/api/dashboard") && method.equals("GET")) {
            LocalDate date = queryDate(exchange);
            sendJson(exchange, 200, dashboard(user, date));
        } else if (path.equals("/api/health-profile") && method.equals("GET")) {
            sendJson(exchange, 200, healthProfiles.profile(user.id()).orElse(null));
        } else if (path.equals("/api/health-profile") && method.equals("PUT")) {
            HealthProfile profile = healthProfile(readJson(exchange));
            healthProfiles.save(user.id(), profile);
            sendJson(exchange, 200, healthProfiles.analysis(user.id()).orElseThrow());
        } else if (path.equals("/api/health-analysis") && method.equals("GET")) {
            sendJson(exchange, 200, healthProfiles.analysis(user.id()).orElse(null));
        } else if (path.equals("/api/diet-plan") && method.equals("GET")) {
            sendJson(exchange, 200, dietPlanView(user, false));
        } else if (path.equals("/api/diet-plan") && method.equals("POST")) {
            sendJson(exchange, 200, dietPlanView(user, true));
        } else if (path.matches("/api/diet-plan/meals/\\d+") && method.equals("PUT")) {
            JsonNode body = readJson(exchange);
            JsonNode completed = body.get("completed");
            if (completed == null || !completed.isBoolean()) {
                throw new IllegalArgumentException("Meal completion must be true or false.");
            }
            long mealId = Long.parseLong(path.substring("/api/diet-plan/meals/".length()));
            if (!dietPlans.setCompleted(user.id(), mealId, completed.booleanValue())) {
                sendJson(exchange, 404, Map.of("error", "Planned meal not found."));
            } else {
                sendJson(exchange, 200, Map.of("completed", completed.booleanValue()));
            }
        } else if (path.equals("/api/analytics") && method.equals("GET")) {
            Map<String, String> parameters = query(exchange);
            sendJson(exchange, 200, analyticsView(analytics.report(user.id(), parameters.get("period"),
                    parameters.containsKey("date") ? parseDate(parameters.get("date")) : LocalDate.now())));
        } else if (path.equals("/api/recommendations") && method.equals("GET")) {
            sendJson(exchange, 200, recommendations(user));
        } else if (path.equals("/api/consumptions") && method.equals("POST")) {
            JsonNode body = readJson(exchange);
            MealCategory meal;
            try {
                meal = MealCategory.valueOf(text(body, "meal").toUpperCase());
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Choose breakfast, lunch, dinner, or snacks.");
            }
            nutrition.log(user.id(), longValue(body, "foodId"), meal, decimal(body, "quantityGrams"));
            sendJson(exchange, 201, Map.of("ok", true));
        } else if (path.equals("/api/targets") && method.equals("GET")) {
            sendJson(exchange, 200, nutrition.targets(user.id()));
        } else if (path.equals("/api/targets") && method.equals("PUT")) {
            JsonNode body = readJson(exchange);
            NutritionTarget target = new NutritionTarget(decimal(body, "calories"),
                    decimal(body, "protein"), decimal(body, "carbohydrates"), decimal(body, "fat"));
            nutrition.saveTargets(user.id(), target);
            sendJson(exchange, 200, target);
        } else if (path.equals("/api/water") && method.equals("POST")) {
            nutrition.logWater(user.id(), decimal(readJson(exchange), "millilitres"));
            sendJson(exchange, 201, Map.of("ok", true));
        } else if (path.equals("/api/water-target") && method.equals("GET")) {
            sendJson(exchange, 200, nullableValue("millilitres", nutrition.waterTarget(user.id())));
        } else if (path.equals("/api/water-target") && method.equals("PUT")) {
            BigDecimal target = decimal(readJson(exchange), "millilitres");
            nutrition.saveWaterTarget(user.id(), target);
            sendJson(exchange, 200, Map.of("millilitres", target));
        } else if (path.equals("/api/water/history") && method.equals("GET")) {
            int limit = queryInteger(query(exchange), "limit", 100);
            sendJson(exchange, 200, nutrition.waterHistory(user.id(), limit).stream()
                    .map(this::waterIntakeView).toList());
        } else if (path.equals("/api/history") && method.equals("GET")) {
            int limit = queryInteger(query(exchange), "limit", 100);
            sendJson(exchange, 200, nutrition.consumptionHistory(user.id(), limit).stream()
                    .map(this::consumptionView).toList());
        } else if (path.equals("/api/reports/export") && method.equals("GET")) {
            LocalDate date = queryDate(exchange);
            String csv = CsvExporter.exportToString(user, date,
                    nutrition.dailySummary(user.id(), date), nutrition.targets(user.id()));
            sendCsv(exchange, 200, csv, "nutritrack-report-" + date + ".csv");
        } else if (path.equals("/api/reports/import") && method.equals("POST")) {
            String filename = query(exchange).get("filename");
            var result = reportImports.importReport(user.id(), filename, readCsv(exchange));
            sendJson(exchange, result.alreadyImported() ? 200 : 201, result);
        } else {
            sendJson(exchange, 404, Map.of("error", "Endpoint not found."));
        }
    }

    private Object searchFoods(HttpExchange exchange) throws SQLException {
        Map<String, String> parameters = query(exchange);
        FoodCategory category = null;
        if (parameters.containsKey("category") && !parameters.get("category").isBlank()) {
            category = FoodCategory.fromLabel(parameters.get("category"));
        }
        BigDecimal minimumProtein = queryDecimal(parameters, "minimumProtein");
        BigDecimal maximumCalories = queryDecimal(parameters, "maximumCalories");
        ServingSize servingSize = queryServingSize(parameters.get("servingSize"));
        String name = parameters.get("name");
        var matches = name != null && name.trim().matches("\\d+") && category == null
                && minimumProtein == null && maximumCalories == null && servingSize == null
                ? foods.search(name) : foods.searchFoods(name, category, minimumProtein, maximumCalories, servingSize);
        if (parameters.containsKey("sort")) {
            boolean descending = "desc".equalsIgnoreCase(parameters.get("order"));
            return foods.sortFoods(matches, parameters.get("sort"), descending);
        }
        return matches;
    }

    private Map<String, Object> dashboard(User user, LocalDate date) throws SQLException {
        NutritionSummary summary = nutrition.dailySummary(user.id(), date);
        BigDecimal water = nutrition.dailyWaterIntake(user.id(), date);
        BigDecimal waterTarget = nutrition.waterTarget(user.id());
        NutritionTarget target = nutrition.targets(user.id());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", date.toString());
        result.put("calories", summary.calories());
        result.put("protein", summary.protein());
        result.put("carbohydrates", summary.carbohydrates());
        result.put("fat", summary.fat());
        result.put("waterMl", water);
        result.put("waterTargetMl", waterTarget);
        result.put("target", target);
        result.put("entries", summary.consumptions().stream().map(this::consumptionView).toList());
        result.put("mealTotals", mealTotals(summary));
        result.put("alerts", nutritionAlerts.alerts(summary, target, water, waterTarget,
                date, java.time.LocalDateTime.now()));
        return result;
    }

    private List<Map<String, Object>> recommendations(User user) throws SQLException {
        HealthProfile profile = healthProfiles.profile(user.id()).orElse(null);
        NutritionTarget target = nutrition.targets(user.id());
        if (profile == null || target == null) {
            return List.of();
        }
        NutritionSummary summary = nutrition.dailySummary(user.id(), LocalDate.now());
        var available = foods.all().stream().filter(food -> switch (profile.dietaryPreference()) {
            case VEGAN -> !food.category().equalsIgnoreCase("Dairy")
                    && !food.category().equalsIgnoreCase("Protein");
            case VEGETARIAN -> !food.category().equalsIgnoreCase("Protein");
            case NON_VEGETARIAN -> true;
        }).toList();
        List<Map<String, Object>> groups = new java.util.ArrayList<>();
        if (summary.protein().compareTo(target.protein()) < 0) {
            var matches = available.stream()
                    .filter(food -> food.proteinPer100g().signum() > 0)
                    .sorted(java.util.Comparator.comparing(Food::proteinPer100g).reversed()
                            .thenComparing(Food::caloriesPer100g))
                    .limit(3).toList();
            groups.add(recommendationGroup("Protein-rich options",
                    "Your logged protein is below today's target.", matches));
        }
        if (target.calories().signum() > 0
                && summary.calories().compareTo(target.calories().multiply(new BigDecimal("0.8"))) >= 0) {
            var matches = available.stream()
                    .filter(food -> food.caloriesPer100g().compareTo(new BigDecimal("150")) <= 0)
                    .sorted(java.util.Comparator.comparing(Food::caloriesPer100g)
                            .thenComparing(Food::proteinPer100g, java.util.Comparator.reverseOrder()))
                    .limit(3).toList();
            groups.add(recommendationGroup("Lower-calorie choices",
                    "You are approaching your daily calorie target.", matches));
        }
        return groups;
    }

    private Map<String, Object> recommendationGroup(String title, String reason, List<Food> foods) {
        Map<String, Object> group = new LinkedHashMap<>();
        group.put("title", title);
        group.put("reason", reason);
        group.put("foods", foods.stream().map(food -> Map.of(
                "name", food.name(),
                "caloriesPer100g", food.caloriesPer100g(),
                "proteinPer100g", food.proteinPer100g())).toList());
        return group;
    }

    private HealthProfile healthProfile(JsonNode body) {
        try {
            return new HealthProfile(integer(body, "age"),
                    BiologicalSex.valueOf(text(body, "sex").toUpperCase(Locale.ROOT)),
                    decimal(body, "heightCm"), decimal(body, "weightKg"),
                    ActivityLevel.valueOf(text(body, "activityLevel").toUpperCase(Locale.ROOT)),
                    DietaryPreference.valueOf(text(body, "dietaryPreference").toUpperCase(Locale.ROOT)),
                    WeightGoal.valueOf(text(body, "weightGoal").toUpperCase(Locale.ROOT)),
                    optionalDecimal(body, "goalWeightKg"));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Choose valid health profile options.");
        }
    }

    private int integer(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || !value.canConvertToInt()) {
            throw new IllegalArgumentException(field + " must be a whole number.");
        }
        return value.intValue();
    }

    private Map<String, Object> analyticsView(AnalyticsReport report) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", report.period());
        result.put("startDate", report.startDate().toString());
        result.put("endDate", report.endDate().toString());
        result.put("days", report.days().stream().map(this::dailyAnalyticsView).toList());
        result.put("weightHistory", report.weightHistory().stream().map(this::weightEntryView).toList());
        result.put("trackedDays", report.trackedDays());
        result.put("goalAchievementPercent", report.goalAchievementPercent());
        return result;
    }

    private Map<String, Object> dailyAnalyticsView(DailyAnalytics day) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", day.date().toString());
        result.put("calories", day.calories());
        result.put("protein", day.protein());
        result.put("carbohydrates", day.carbohydrates());
        result.put("fat", day.fat());
        result.put("waterMl", day.waterMl());
        return result;
    }

    private Map<String, Object> weightEntryView(WeightEntry entry) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", entry.date().toString());
        result.put("weightKg", entry.weightKg());
        return result;
    }

    private Map<String, Object> dietPlanView(User user, boolean regenerate) throws SQLException {
        var plan = regenerate ? dietPlans.regenerate(user.id(), LocalDate.now())
                : dietPlans.current(user.id(), LocalDate.now());
        var analysis = healthProfiles.analysis(user.id()).orElseThrow();
        Map<LocalDate, List<DietPlanMeal>> mealsByDate = new LinkedHashMap<>();
        for (DietPlanMeal meal : plan.meals()) {
            mealsByDate.computeIfAbsent(meal.date(), ignored -> new java.util.ArrayList<>()).add(meal);
        }
        List<Map<String, Object>> days = new java.util.ArrayList<>();
        for (int day = 0; day < 7; day++) {
            LocalDate date = plan.weekStartDate().plusDays(day);
            List<DietPlanMeal> meals = mealsByDate.getOrDefault(date, List.of());
            NutritionSummary actual = nutrition.dailySummary(user.id(), date);
            BigDecimal plannedCalories = meals.stream().map(DietPlanMeal::calories)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal plannedProtein = meals.stream().map(DietPlanMeal::protein)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal plannedCarbohydrates = meals.stream().map(DietPlanMeal::carbohydrates)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal plannedFat = meals.stream().map(DietPlanMeal::fat)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, Object> dayView = new LinkedHashMap<>();
            dayView.put("date", date.toString());
            dayView.put("planned", nutritionAmounts(plannedCalories, plannedProtein,
                    plannedCarbohydrates, plannedFat));
            dayView.put("actual", nutritionAmounts(actual.calories(), actual.protein(),
                    actual.carbohydrates(), actual.fat()));
            dayView.put("meals", meals.stream().map(this::dietPlanMealView).toList());
            days.add(dayView);
        }
        long completedMeals = plan.meals().stream().filter(DietPlanMeal::completed).count();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("weekStartDate", plan.weekStartDate().toString());
        result.put("weekEndDate", plan.weekStartDate().plusDays(6).toString());
        result.put("goal", analysis.profile().weightGoal());
        result.put("dietaryPreference", analysis.profile().dietaryPreference());
        result.put("dailyTargets", analysis.recommendedTargets());
        result.put("days", days);
        result.put("completedMeals", completedMeals);
        result.put("totalMeals", plan.meals().size());
        return result;
    }

    private Map<String, Object> dietPlanMealView(DietPlanMeal meal) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", meal.id());
        result.put("category", meal.category());
        result.put("completed", meal.completed());
        result.put("items", meal.items().stream().map(this::dietPlanItemView).toList());
        result.put("nutrition", nutritionAmounts(meal.calories(), meal.protein(),
                meal.carbohydrates(), meal.fat()));
        return result;
    }

    private Map<String, Object> dietPlanItemView(DietPlanItem item) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("food", item.food().name());
        result.put("quantityGrams", item.quantityGrams());
        result.put("calories", item.calories());
        result.put("protein", item.protein());
        result.put("carbohydrates", item.carbohydrates());
        result.put("fat", item.fat());
        return result;
    }

    private Map<String, BigDecimal> nutritionAmounts(BigDecimal calories, BigDecimal protein,
                                                     BigDecimal carbohydrates, BigDecimal fat) {
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        result.put("calories", calories);
        result.put("protein", protein);
        result.put("carbohydrates", carbohydrates);
        result.put("fat", fat);
        return result;
    }

    private Map<String, Map<String, BigDecimal>> mealTotals(NutritionSummary summary) {
        Map<String, Map<String, BigDecimal>> totals = new LinkedHashMap<>();
        for (MealCategory meal : MealCategory.values()) {
            var entries = summary.consumptions().stream()
                    .filter(entry -> entry.mealCategory() == meal).toList();
            Map<String, BigDecimal> amounts = new LinkedHashMap<>();
            amounts.put("calories", sum(entries, Consumption::calories));
            amounts.put("protein", sum(entries, Consumption::protein));
            amounts.put("carbohydrates", sum(entries, Consumption::carbohydrates));
            amounts.put("fat", sum(entries, Consumption::fat));
            totals.put(meal.name(), amounts);
        }
        return totals;
    }

    private BigDecimal sum(java.util.List<Consumption> entries,
                           java.util.function.Function<Consumption, BigDecimal> amount) {
        return entries.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Map<String, Object> consumptionView(Consumption entry) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entry.id());
        result.put("food", entry.food().name());
        result.put("meal", entry.mealCategory());
        result.put("quantityGrams", entry.quantityGrams());
        result.put("consumedAt", entry.consumedAt().toString());
        result.put("calories", entry.calories());
        result.put("protein", entry.protein());
        result.put("carbohydrates", entry.carbohydrates());
        result.put("fat", entry.fat());
        return result;
    }

    private Map<String, Object> waterIntakeView(WaterIntake entry) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entry.id());
        result.put("millilitres", entry.millilitres());
        result.put("consumedAt", entry.consumedAt().toString());
        return result;
    }

    private Food addFood(JsonNode body) throws SQLException {
        return foods.add(text(body, "name"), text(body, "category"),
                decimal(body, "caloriesPer100g"), decimal(body, "proteinPer100g"),
                decimal(body, "carbohydratesPer100g"), decimal(body, "fatPer100g"),
                optionalDecimal(body, "cupGrams"), optionalDecimal(body, "pieceGrams"),
                optionalDecimal(body, "servingGrams"));
    }

    private long foodId(String path) {
        try {
            return Long.parseLong(path.substring("/api/foods/".length()));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Food ID must be a whole number.");
        }
    }

    private ServingSize queryServingSize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            ServingSize size = ServingSize.valueOf(value.toUpperCase(Locale.ROOT));
            if (size == ServingSize.ONE_HUNDRED_GRAMS) {
                return null;
            }
            return size;
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Serving size must be ONE_CUP, ONE_PIECE, or ONE_SERVING.");
        }
    }

    private int queryInteger(Map<String, String> parameters, String name, int defaultValue) {
        String value = parameters.get(name);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(name + " must be a whole number.");
        }
    }

    private LocalDate queryDate(HttpExchange exchange) {
        Map<String, String> parameters = query(exchange);
        return parameters.containsKey("date") ? parseDate(parameters.get("date")) : LocalDate.now();
    }

    private Map<String, Object> nullableValue(String key, Object value) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(key, value);
        return result;
    }

    private String readCsv(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_CSV_BYTES + 1);
        if (bytes.length > MAX_CSV_BYTES) {
            throw new IllegalArgumentException("CSV file exceeds the 5 MB limit.");
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private void sendCsv(HttpExchange exchange, int status, String csv, String filename) throws IOException {
        byte[] bytes = csv.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/csv; charset=utf-8");
        exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private void serveStatic(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("GET")) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed."));
            return;
        }
        String path = exchange.getRequestURI().getPath();
        String resource = switch (path) {
            case "/", "/index.html" -> "/static/index.html";
            case "/app.css" -> "/static/app.css";
            case "/details.css" -> "/static/details.css";
            case "/app.js" -> "/static/app.js";
            default -> null;
        };
        if (resource == null) {
            sendJson(exchange, 404, Map.of("error", "Page not found."));
            return;
        }
        try (var input = WebServer.class.getResourceAsStream(resource)) {
            if (input == null) {
                throw new IOException("Missing web resource: " + resource);
            }
            byte[] content = input.readAllBytes();
            exchange.getResponseHeaders().set("Content-Type",
                    resource.endsWith(".css") ? "text/css; charset=utf-8"
                            : resource.endsWith(".js") ? "text/javascript; charset=utf-8"
                            : "text/html; charset=utf-8");
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            exchange.getResponseHeaders().set("Content-Security-Policy",
                    "default-src 'self'; style-src 'self'; script-src 'self'; img-src 'self' data:; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'");
            exchange.sendResponseHeaders(200, content.length);
            exchange.getResponseBody().write(content);
        }
    }

    private JsonNode readJson(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_REQUEST_BYTES + 1);
        if (bytes.length > MAX_REQUEST_BYTES) {
            throw new IllegalArgumentException("Request body is too large.");
        }
        try {
            JsonNode body = JSON.readTree(bytes);
            if (body == null || !body.isObject()) {
                throw new IllegalArgumentException("A JSON object is required.");
            }
            return body;
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Request body must be valid JSON.");
        }
    }

    private void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = JSON.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private User authenticatedUser(HttpExchange exchange) {
        String token = cookie(exchange, SESSION_COOKIE);
        Session session = token == null ? null : sessions.get(token);
        if (session == null || session.expiresAt() < System.currentTimeMillis()) {
            if (token != null) {
                sessions.remove(token);
            }
            throw new UnauthorizedException("Please log in to continue.");
        }
        sessions.put(token, new Session(session.user(), System.currentTimeMillis() + SESSION_LIFETIME_MILLIS));
        return session.user();
    }

    private void createSession(HttpExchange exchange, User user) {
        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        sessions.put(token, new Session(user, System.currentTimeMillis() + SESSION_LIFETIME_MILLIS));
        exchange.getResponseHeaders().add("Set-Cookie", SESSION_COOKIE + "=" + token
                + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + SESSION_LIFETIME_MILLIS / 1000);
    }

    private String cookie(HttpExchange exchange, String name) {
        String header = exchange.getRequestHeaders().getFirst("Cookie");
        if (header == null) {
            return null;
        }
        for (String part : header.split(";")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length == 2 && pair[0].equals(name)) {
                return pair[1];
            }
        }
        return null;
    }

    private Map<String, String> query(HttpExchange exchange) {
        Map<String, String> values = new HashMap<>();
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery != null) {
            for (String part : rawQuery.split("&")) {
                String[] pair = part.split("=", 2);
                String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
                String value = pair.length == 2 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "";
                values.put(key, value);
            }
        }
        return values;
    }

    private String text(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || value.isNull()) {
            return "";
        }
        if (!value.isValueNode()) {
            throw new IllegalArgumentException(field + " must be text.");
        }
        return value.asText();
    }

    private BigDecimal decimal(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || !value.isNumber()) {
            throw new IllegalArgumentException(field + " must be a number.");
        }
        return value.decimalValue();
    }

    private BigDecimal optionalDecimal(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isNumber()) {
            throw new IllegalArgumentException(field + " must be a number.");
        }
        return value.decimalValue();
    }

    private long longValue(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || !value.canConvertToLong()) {
            throw new IllegalArgumentException(field + " must be a whole number.");
        }
        return value.longValue();
    }

    private BigDecimal queryDecimal(Map<String, String> parameters, String name) {
        String value = parameters.get(name);
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(name + " must be a number.");
        }
    }

    private LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Date must use YYYY-MM-DD format.");
        }
    }

    private Map<String, Object> userView(User user) {
        return Map.of("id", user.id(), "name", user.name(), "email", user.email());
    }

    private record Session(User user, long expiresAt) {
    }

    private static final class UnauthorizedException extends IllegalArgumentException {
        private UnauthorizedException(String message) {
            super(message);
        }
    }
}
