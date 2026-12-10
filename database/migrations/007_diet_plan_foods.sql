USE nutritrack;

INSERT INTO foods (
    name, category, calories_per_100g, protein_per_100g, carbohydrates_per_100g, fat_per_100g,
    cup_grams, piece_grams, serving_grams
)
SELECT seed.name, seed.category, seed.calories, seed.protein, seed.carbohydrates, seed.fat,
       seed.cup_grams, seed.piece_grams, seed.serving_grams
FROM (
    SELECT 'Oats, dry' AS name, 'Grains' AS category, 389.00 AS calories, 16.90 AS protein,
           66.30 AS carbohydrates, 6.90 AS fat, NULL AS cup_grams, NULL AS piece_grams,
           40.00 AS serving_grams
    UNION ALL SELECT 'Sambar, cooked', 'Vegetables', 80.00, 3.50, 13.00, 2.00, 240.00, NULL, 240.00
    UNION ALL SELECT 'Besan chilla', 'Grains', 165.00, 8.50, 21.00, 5.50, NULL, NULL, 120.00
    UNION ALL SELECT 'Dalia, cooked', 'Grains', 83.00, 3.10, 18.70, 0.20, 200.00, NULL, 200.00
    UNION ALL SELECT 'Sprouts, mixed', 'Vegetables', 100.00, 7.00, 16.00, 1.00, 100.00, NULL, 100.00
    UNION ALL SELECT 'Whole wheat toast', 'Grains', 265.00, 9.00, 49.00, 3.20, NULL, 30.00, 30.00
    UNION ALL SELECT 'Mixed vegetable sabzi', 'Vegetables', 85.00, 2.40, 11.00, 3.50, 200.00, NULL, 200.00
    UNION ALL SELECT 'Aloo gobi sabzi', 'Vegetables', 90.00, 3.00, 14.00, 2.50, 200.00, NULL, 200.00
    UNION ALL SELECT 'Vegetable khichdi', 'Grains', 120.00, 4.00, 20.00, 2.50, 200.00, NULL, 200.00
    UNION ALL SELECT 'Vegetable pulao', 'Grains', 155.00, 4.00, 27.00, 3.50, 200.00, NULL, 200.00
    UNION ALL SELECT 'Soy milk, unsweetened', 'Beverages', 33.00, 3.30, 1.80, 1.80, 243.00, NULL, 243.00
    UNION ALL SELECT 'Tofu', 'Vegetables', 76.00, 8.10, 1.90, 4.80, NULL, NULL, 100.00
) AS seed
LEFT JOIN foods AS existing ON existing.name = seed.name
WHERE existing.id IS NULL;
