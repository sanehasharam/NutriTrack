package com.nutritrack;

import com.nutritrack.dao.ConsumptionDao;
import com.nutritrack.dao.AnalyticsDao;
import com.nutritrack.dao.DietPlanDao;
import com.nutritrack.dao.FoodDao;
import com.nutritrack.dao.HealthProfileDao;
import com.nutritrack.dao.ReportImportDao;
import com.nutritrack.dao.TargetDao;
import com.nutritrack.dao.UserDao;
import com.nutritrack.database.DatabaseConnection;
import com.nutritrack.service.FoodService;
import com.nutritrack.service.AnalyticsService;
import com.nutritrack.service.HealthProfileService;
import com.nutritrack.service.NutritionService;
import com.nutritrack.service.ReportImportService;
import com.nutritrack.service.UserService;
import com.nutritrack.service.WeeklyDietPlanService;
import com.nutritrack.web.WebServer;

import java.io.IOException;

public class WebMain {
    public static void main(String[] args) throws IOException {
        var connectionFactory = new DatabaseConnection();
        var users = new UserService(new UserDao(connectionFactory));
        var foods = new FoodService(new FoodDao(connectionFactory));
        var nutrition = new NutritionService(
                new ConsumptionDao(connectionFactory), new TargetDao(connectionFactory));
        var reportImports = new ReportImportService(foods, new ReportImportDao(connectionFactory));
        var healthProfiles = new HealthProfileService(new HealthProfileDao(connectionFactory));
        var dietPlans = new WeeklyDietPlanService(new DietPlanDao(connectionFactory), foods, healthProfiles);
        var analytics = new AnalyticsService(new AnalyticsDao(connectionFactory),
                new HealthProfileDao(connectionFactory), new TargetDao(connectionFactory));
        int port = Integer.parseInt(System.getenv().getOrDefault("NUTRITRACK_WEB_PORT", "8080"));
        new WebServer(users, foods, nutrition, reportImports, healthProfiles, analytics, dietPlans, port).start();
    }
}
