USE nutritrack;

INSERT INTO foods (
    name, category, calories_per_100g, protein_per_100g, carbohydrates_per_100g, fat_per_100g,
    cup_grams, piece_grams, serving_grams
)
SELECT seed.name, seed.category, seed.calories, seed.protein, seed.carbohydrates, seed.fat,
       seed.cup_grams, seed.piece_grams, seed.serving_grams
FROM (
    SELECT 'Oats + Milk' AS name, 'Dairy' AS category, 143.00 AS calories, 6.59 AS protein,
           20.18 AS carbohydrates, 4.16 AS fat, NULL AS cup_grams, NULL AS piece_grams,
           300.00 AS serving_grams
    UNION ALL SELECT 'Idli + Sambar', 'Grains', 69.00, 2.75, 12.50, 1.20, NULL, NULL, 240.00
    UNION ALL SELECT 'Dalia + Milk', 'Dairy', 74.20, 3.12, 13.14, 1.42, NULL, NULL, 300.00
    UNION ALL SELECT 'Sprouts + Toast', 'Vegetables', 157.75, 7.70, 27.55, 1.77, NULL, NULL, 180.00
    UNION ALL SELECT 'Dal Chawal', 'Grains', 125.00, 4.75, 24.19, 0.34, NULL, NULL, 300.00
    UNION ALL SELECT 'Roti + Sabzi', 'Grains', 191.00, 5.70, 28.50, 5.50, NULL, NULL, 250.00
    UNION ALL SELECT 'Rajma Rice', 'Grains', 128.50, 5.68, 25.49, 0.39, NULL, NULL, 300.00
    UNION ALL SELECT 'Chole + Roti', 'Grains', 230.50, 8.93, 36.71, 5.05, NULL, NULL, 300.00
    UNION ALL SELECT 'Dal + Brown Rice', 'Grains', 121.50, 4.77, 22.89, 0.69, NULL, NULL, 300.00
    UNION ALL SELECT 'Aloo Gobi + Roti', 'Grains', 193.50, 6.00, 30.00, 5.00, NULL, NULL, 300.00
    UNION ALL SELECT 'Chole Rice', 'Grains', 147.00, 5.78, 27.80, 1.44, NULL, NULL, 300.00
    UNION ALL SELECT 'Roti + Paneer', 'Dairy', 281.00, 13.65, 23.60, 14.15, NULL, NULL, 250.00
    UNION ALL SELECT 'Roti + Curd', 'Dairy', 179.00, 6.24, 25.33, 5.38, NULL, NULL, 250.00
    UNION ALL SELECT 'Pulao + Curd', 'Dairy', 108.00, 3.74, 15.83, 3.38, NULL, NULL, 300.00
    UNION ALL SELECT 'Oats + Soy Milk', 'Beverages', 122.00, 6.70, 17.93, 3.08, NULL, NULL, 300.00
    UNION ALL SELECT 'Roti + Tofu', 'Vegetables', 186.50, 8.55, 23.95, 6.15, NULL, NULL, 250.00
    UNION ALL SELECT 'Pulao + Sabzi', 'Vegetables', 120.00, 3.20, 19.00, 3.50, NULL, NULL, 300.00
    UNION ALL SELECT 'Egg + Toast', 'Protein', 210.00, 10.79, 25.06, 6.91, NULL, NULL, 180.00
    UNION ALL SELECT 'Chicken + Rice', 'Protein', 147.50, 16.86, 14.09, 1.93, NULL, NULL, 300.00
    UNION ALL SELECT 'Fish + Roti', 'Protein', 223.50, 15.50, 23.00, 6.75, NULL, NULL, 250.00
) AS seed
LEFT JOIN foods AS existing ON existing.name = seed.name
WHERE existing.id IS NULL;
