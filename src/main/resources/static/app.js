const categories = ["Fruits", "Vegetables", "Dairy", "Grains", "Protein", "Fast Food", "Beverages"];
const $ = (selector) => document.querySelector(selector);
let currentUser = null;
let selectedFood = null;
let searchTimer = null;
let editingFoodId = null;
let dashboardTimer = null;
let latestHealthAnalysis = null;
let latestDashboard = null;

async function api(path, options = {}) {
  const { headers = {}, ...requestOptions } = options;
  const response = await fetch(`/api${path}`, {
    ...requestOptions,
    credentials: "same-origin",
    headers: { "Content-Type": "application/json", ...headers }
  });
  if (response.status === 204) return null;
  const data = await response.json();
  if (!response.ok) throw new Error(data.error || "Something went wrong.");
  return data;
}

function showAuthError(message = "") {
  $("#auth-error").textContent = message;
}

function setAuthMode(register) {
  $("#name-field").classList.toggle("hidden", !register);
  $("#name-field").querySelector("input").required = register;
  $("#auth-eyebrow").textContent = register ? "YOUR JOURNEY STARTS HERE" : "WELCOME BACK";
  $("#auth-title").textContent = register ? "Create account" : "Sign in";
  $("#auth-description").textContent = register
    ? "A few details and you're ready to go."
    : "Pick up where you left off.";
  $("#auth-submit").innerHTML = `${register ? "Create account" : "Sign in"} <span>→</span>`;
  $("#auth-switch-text").textContent = register ? "Already have an account?" : "New to NutriTrack?";
  $("#auth-switch").textContent = register ? "Sign in" : "Create an account";
  $("#auth-form").dataset.mode = register ? "register" : "login";
  $("#auth-form").elements.password.autocomplete = register ? "new-password" : "current-password";
  showAuthError();
}

async function bootstrap() {
  categories.forEach((category) => {
    $("#category-filter").add(new Option(category, category));
    $("#new-food-category").add(new Option(category, category));
  });
  const today = new Date();
  $("#report-date").value = new Date(today.getTime() - today.getTimezoneOffset() * 60000)
    .toISOString().slice(0, 10);
  try {
    currentUser = await api("/me");
    showApp();
  } catch {
    $("#auth-view").classList.remove("hidden");
  }
}

function setupNavigation() {
  const links = [...document.querySelectorAll(".nav-link")];
  const targets = links
    .map((link) => document.querySelector(link.getAttribute("href")))
    .filter(Boolean);

  const observer = new IntersectionObserver((entries) => {
    const visible = entries
      .filter((entry) => entry.isIntersecting)
      .sort((a, b) => b.intersectionRatio - a.intersectionRatio)[0];
    if (!visible) return;
    links.forEach((link) => {
      link.classList.toggle("active", link.getAttribute("href") === `#${visible.target.id}`);
    });
  }, { rootMargin: "-20% 0px -65% 0px", threshold: [0.05, 0.25, 0.5] });

  targets.forEach((target) => observer.observe(target));
}

function showApp() {
  clearInterval(dashboardTimer);
  $("#auth-view").classList.add("hidden");
  $("#app-view").classList.remove("hidden");
  setupNavigation();
  $("#health-profile-form").reset();
  $("#target-form").reset();
  latestHealthAnalysis = null;
  latestDashboard = null;
  $("#goal-weight-field").classList.add("hidden");
  $("#health-analysis").innerHTML = '<p class="muted">Save your profile to see BMI, BMR, TDEE, and personalized target suggestions.</p>';
  $("#health-comparison").replaceChildren();
  $("#apply-health-targets").disabled = true;
  delete $("#apply-health-targets").dataset.targets;
  $("#recommendations").innerHTML = '<article class="card recommendation-card"><p class="muted">Complete your health profile and set nutrition goals to receive suggestions.</p></article>';
  $("#user-name").textContent = currentUser.name;
  $("#user-avatar").textContent = currentUser.name.trim().charAt(0).toUpperCase();
  $("#greeting").innerHTML = `Hello, ${escapeHtml(currentUser.name.split(" ")[0])} <span>✳</span>`;
  refreshDashboard();
  loadHealthProfile();
  loadDietPlan();
  refreshAnalytics();
  loadRecommendations();
  loadFoods();
  loadHistory();
  dashboardTimer = setInterval(refreshDashboard, 15 * 60 * 1000);
}

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, (character) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  })[character]);
}

function number(value) {
  return Number(value || 0);
}

function fmt(value) {
  return number(value).toLocaleString(undefined, { maximumFractionDigits: 1 });
}

async function refreshDashboard() {
  try {
    const report = await api(`/dashboard?date=${encodeURIComponent($("#report-date").value)}`);
    latestDashboard = report;
    $("#date-caption").textContent = new Date(`${report.date}T12:00:00`).toLocaleDateString(undefined, {
      weekday: "long", month: "long", day: "numeric"
    });
    const metrics = [
      ["Calories", report.calories, "kcal", report.target?.calories, "◉"],
      ["Protein", report.protein, "g", report.target?.protein, "◇"],
      ["Carbohydrates", report.carbohydrates, "g", report.target?.carbohydrates, "⌁"],
      ["Healthy fats", report.fat, "g", report.target?.fat, "◌"]
    ];
    $("#metric-grid").innerHTML = metrics.map(([label, consumed, unit, target, icon]) => {
      const progress = target > 0 ? Math.min(100, number(consumed) / number(target) * 100) : 0;
      const progressClass = `progress-${Math.round(progress / 5) * 5}`;
      const state = target > 0
        ? number(consumed) > number(target) ? "Goal exceeded"
          : number(consumed) === number(target) ? "Goal achieved" : "In progress"
        : "No target set";
      return `<article class="metric-card">
        <div class="metric-head"><span>${label}</span><span class="metric-icon">${icon}</span></div>
        <div class="metric-value"><strong>${fmt(consumed)}</strong><small>${unit}${target > 0 ? ` / ${fmt(target)} ${unit}` : " consumed"}</small></div>
        <div class="metric-track"><span class="${progressClass}"></span></div>
        <div class="metric-foot"><span>${state} · ${target > 0 ? `${Math.round(progress)}%` : "set goal below"}</span><span>${target > 0 ? `${fmt(Math.max(0, target - consumed))} left` : "—"}</span></div>
      </article>`;
    }).join("");
    $("#water-total").textContent = fmt(report.waterMl);
    $("#water-litres").textContent = `${(number(report.waterMl) / 1000).toFixed(3)} L`;
    const waterTarget = number(report.waterTargetMl);
    const waterProgress = waterTarget > 0
      ? Math.min(100, number(report.waterMl) / waterTarget * 100) : 0;
    $("#water-progress").className = `progress-${Math.round(waterProgress / 5) * 5}`;
    $("#water-goal-status").textContent = waterTarget > 0
      ? number(report.waterMl) >= waterTarget
        ? `Daily goal reached · ${Math.round(waterProgress)}%`
        : `${fmt(waterTarget - number(report.waterMl))} ml to your daily goal · ${Math.round(waterProgress)}%`
      : "Set a daily water goal to track progress.";
    $("#water-target-form").elements.millilitres.value = report.waterTargetMl || "";
    $("#daily-entries").innerHTML = report.entries.length
      ? report.entries.map((entry) => `<div class="daily-entry"><strong>${escapeHtml(entry.food)}</strong>
          <span>${escapeHtml(entry.meal.toLowerCase())}</span><span>${fmt(entry.quantityGrams)} g</span>
          <span>${fmt(entry.calories)} kcal</span></div>`).join("")
      : '<div class="daily-empty">Nothing logged for this day yet. Your next meal is a fresh start.</div>';
    $("#meal-totals").innerHTML = Object.entries(report.mealTotals).map(([meal, totals]) =>
      `<tr><td>${escapeHtml(mealLabel(meal))}</td><td>${fmt(totals.calories)} kcal</td>
       <td>${fmt(totals.protein)} g</td><td>${fmt(totals.carbohydrates)} g</td><td>${fmt(totals.fat)} g</td></tr>`
    ).join("");
    const nutrientGoals = [
      ["calories", report.calories], ["protein", report.protein],
      ["carbohydrates", report.carbohydrates], ["fat", report.fat]
    ].filter(([key]) => number(report.target?.[key]) > 0);
    const achieved = nutrientGoals.filter(([key, consumed]) => number(consumed) >= number(report.target[key]));
    $("#daily-insight").textContent = nutrientGoals.length
      ? `${achieved.length} of ${nutrientGoals.length} nutrition goals achieved or exceeded. ${
        achieved.length === nutrientGoals.length ? "All set for today." : "Keep an eye on the goals still in progress."
      }`
      : "Set nutrition goals to see your daily progress insights.";
    $("#nutrition-alerts").innerHTML = (report.alerts || []).map((alert) =>
      `<p class="nutrition-alert" role="status">${escapeHtml(alert)}</p>`
    ).join("");
    renderHealthComparison();
    if (report.target) {
      for (const field of ["calories", "protein", "carbohydrates", "fat"]) {
        $("#target-form").elements[field].value = report.target[field];
      }
    }
    return true;
  } catch (error) {
    showNotice($("#meal-message"), error.message);
    return false;
  }
}

async function loadHealthProfile() {
  try {
    const profile = await api("/health-profile");
    if (!profile) return;
    const form = $("#health-profile-form");
    for (const field of ["age", "sex", "heightCm", "weightKg", "activityLevel",
      "dietaryPreference", "weightGoal", "goalWeightKg"]) {
      form.elements[field].value = profile[field] ?? "";
    }
    updateGoalWeightField();
    const analysis = await api("/health-analysis");
    if (analysis) renderHealthAnalysis(analysis);
  } catch (error) {
    showNotice($("#health-profile-message"), error.message);
  }
}

function renderHealthAnalysis(analysis) {
  latestHealthAnalysis = analysis;
  const targets = analysis.recommendedTargets;
  const profile = analysis.profile;
  const goalWeight = profile.goalWeightKg
    ? `<div><span>Weight goal</span><strong>${fmt(profile.goalWeightKg)} kg</strong>
        <small>${fmt(Math.abs(number(profile.weightKg) - number(profile.goalWeightKg)))} kg to goal</small></div>`
    : "";
  $("#health-analysis").innerHTML = `
    <div><span>BMI</span><strong>${fmt(analysis.bmi)}</strong><small>${escapeHtml(analysis.bmiCategory)}</small></div>
    <div><span>BMR</span><strong>${fmt(analysis.bmrCalories)} kcal</strong><small>estimated at rest / day</small></div>
    <div><span>TDEE</span><strong>${fmt(analysis.tdeeCalories)} kcal</strong><small>estimated daily expenditure</small></div>
    <div><span>Suggested calories</span><strong>${fmt(targets.calories)} kcal</strong><small>${escapeHtml(analysis.profile.weightGoal.replaceAll("_", " ").toLowerCase())}</small></div>
    ${goalWeight}
    <div class="suggested-targets"><span>Suggested daily targets</span><small>
      Protein ${fmt(targets.protein)} g · Carbs ${fmt(targets.carbohydrates)} g · Fat ${fmt(targets.fat)} g
    </small></div>`;
  $("#apply-health-targets").disabled = false;
  $("#apply-health-targets").dataset.targets = JSON.stringify(targets);
  renderHealthComparison();
}

function renderHealthComparison() {
  if (!latestHealthAnalysis || !latestDashboard) return;
  const targets = latestHealthAnalysis.recommendedTargets;
  const rows = [
    ["Calories", latestDashboard.calories, targets.calories, "kcal"],
    ["Protein", latestDashboard.protein, targets.protein, "g"],
    ["Carbohydrates", latestDashboard.carbohydrates, targets.carbohydrates, "g"],
    ["Fat", latestDashboard.fat, targets.fat, "g"]
  ];
  $("#health-comparison").innerHTML = `<span>Actual vs suggested · ${escapeHtml(latestDashboard.date)}</span>
    <small>${rows.map(([label, actual, suggested, unit]) =>
      `${label}: ${fmt(actual)} / ${fmt(suggested)} ${unit}`).join(" · ")}</small>`;
}

function updateGoalWeightField() {
  const needsGoalWeight = ["WEIGHT_LOSS", "WEIGHT_GAIN"].includes($("#weight-goal").value);
  $("#goal-weight-field").classList.toggle("hidden", !needsGoalWeight);
  $("#goal-weight-field").querySelector("input").required = needsGoalWeight;
}

async function loadDietPlan(regenerate = false) {
  try {
    const plan = await api("/diet-plan", regenerate ? { method: "POST", body: "{}" } : {});
    renderDietPlan(plan);
    showNotice($("#diet-plan-message"), regenerate ? "Your weekly plan has been regenerated." : "", regenerate);
    return true;
  } catch (error) {
    $("#diet-plan-summary").innerHTML = `<p class="muted">${escapeHtml(error.message)}</p>`;
    $("#diet-plan-days").replaceChildren();
    showNotice($("#diet-plan-message"), "");
    return false;
  }
}

function renderDietPlan(plan) {
  const targets = plan.dailyTargets;
  const completion = plan.totalMeals > 0 ? Math.round(plan.completedMeals / plan.totalMeals * 100) : 0;
  const completionClass = `progress-${Math.round(completion / 5) * 5}`;
  $("#diet-plan-summary").innerHTML = `
    <div><span class="eyebrow">${escapeHtml(plan.weekStartDate)} – ${escapeHtml(plan.weekEndDate)}</span>
      <strong>${escapeHtml(plan.goal.replaceAll("_", " ").toLowerCase())}</strong>
      <small>${escapeHtml(plan.dietaryPreference.replaceAll("_", " ").toLowerCase())} · based on your saved profile</small></div>
    <div class="diet-progress"><strong>${plan.completedMeals} / ${plan.totalMeals}</strong>
      <small>meals completed · ${completion}%</small><span><i class="${completionClass}"></i></span></div>
    <div class="diet-targets"><span>Daily targets</span>
      <small>${fmt(targets.calories)} kcal · ${fmt(targets.protein)} g protein ·
        ${fmt(targets.carbohydrates)} g carbs · ${fmt(targets.fat)} g fat</small></div>`;
  const mealCategories = ["BREAKFAST", "LUNCH", "DINNER", "SNACKS"];
  const comparison = [["Calories", "calories", "kcal"], ["Protein", "protein", "g"],
    ["Carbs", "carbohydrates", "g"], ["Fat", "fat", "g"]];
  $("#diet-plan-days").innerHTML = `<div class="card diet-week-table-wrap">
    <table class="diet-week-table">
      <thead><tr><th>DAY</th><th>BREAKFAST</th><th>LUNCH</th><th>DINNER</th><th>SNACKS</th><th>PLANNED VS ACTUAL</th></tr></thead>
      <tbody>${plan.days.map((day) => {
    const date = new Date(`${day.date}T12:00:00`);
    const meals = mealCategories.map((category) => day.meals.find((meal) => meal.category === category));
    return `<tr>
      <th scope="row" class="diet-day-name"><strong>${date.toLocaleDateString(undefined, { weekday: "long" })}</strong>
        <small>${date.toLocaleDateString(undefined, { month: "short", day: "numeric" })}</small></th>
      ${meals.map(dietPlanMealCell).join("")}
      <td class="diet-actual-cell" data-label="Planned vs actual"><div><strong>Planned</strong>
        ${comparison.map(([label, key, unit]) => `<span>${label}<b>${fmt(day.planned[key])} ${unit}</b></span>`).join("")}
        </div><div><strong>Actual</strong>
        ${comparison.map(([label, key, unit]) => `<span>${label}<b>${fmt(day.actual[key])} ${unit}</b></span>`).join("")}
        </div></td>
    </tr>`;
  }).join("")}</tbody>
    </table>
  </div>`;
}

function dietPlanMealCell(meal) {
  if (!meal) return '<td data-label="Meal"><span class="muted">No meal planned</span></td>';
  return `<td data-label="${escapeHtml(mealLabel(meal.category))}"><div class="diet-table-meal ${meal.completed ? "is-complete" : ""}">
    <strong class="diet-table-meal-title">${escapeHtml(dietPlanMealTitle(meal))}</strong>
    <ul>${meal.items.map((item) => `<li><strong>${escapeHtml(item.food)}</strong>
      <small>${fmt(item.quantityGrams)} g · ${fmt(item.calories)} kcal</small></li>`).join("")}</ul>
    <p>${fmt(meal.nutrition.calories)} kcal · ${fmt(meal.nutrition.protein)} g protein</p>
    <small>${fmt(meal.nutrition.carbohydrates)} g carbs · ${fmt(meal.nutrition.fat)} g fat</small>
    <button type="button" class="mini-button" data-complete-meal="${meal.id}" data-completed="${meal.completed}"
      aria-pressed="${meal.completed}">${meal.completed ? "Undo completion" : "Mark complete"}</button>
  </div></td>`;
}

function dietPlanMealTitle(meal) {
  const labels = {
    "toor dal, cooked": "Dal",
    "rice, white cooked": "Rice",
    "rice, brown cooked": "Brown Rice",
    "roti, whole wheat": "Roti",
    "chickpeas, boiled": "Chole",
    "rajma, cooked": "Rajma",
    "chicken breast, cooked": "Chicken",
    "egg, hard-boiled": "Egg",
    "rohu fish, cooked": "Fish",
    "curd, plain whole-milk": "Curd",
    "poha, cooked": "Poha",
    "upma, cooked": "Upma",
    "oats, dry": "Oats",
    "milk, whole": "Milk",
    "soy milk, unsweetened": "Soy Milk",
    "sambar, cooked": "Sambar",
    "besan chilla": "Besan Chilla",
    "dalia, cooked": "Dalia",
    "sprouts, mixed": "Sprouts",
    "whole wheat toast": "Toast",
    "mixed vegetable sabzi": "Sabzi",
    "vegetable khichdi": "Vegetable Khichdi",
    "vegetable pulao": "Pulao"
  };
  return meal.items.map((item) => labels[item.food.toLowerCase()] || item.food).join(" + ");
}

async function refreshAnalytics() {
  try {
    const report = await api(`/analytics?period=${encodeURIComponent($("#analytics-period").value)}&date=${encodeURIComponent($("#report-date").value)}`);
    $("#analytics-summary").innerHTML = `
      <span>${escapeHtml(report.startDate)} – ${escapeHtml(report.endDate)}</span>
      <strong>${report.goalAchievementPercent}%</strong>
      <small>goal achievement · ${report.trackedDays} tracked days</small>`;
    $("#analytics-days").innerHTML = report.days.map((day) => `<tr>
      <td>${escapeHtml(day.date)}</td><td>${fmt(day.calories)} kcal</td><td>${fmt(day.protein)} g</td>
      <td>${fmt(day.carbohydrates)} g</td><td>${fmt(day.fat)} g</td><td>${fmt(day.waterMl)} ml</td></tr>`
    ).join("");
    const peakCalories = Math.max(1, ...report.days.map((day) => number(day.calories)));
    $("#calorie-trend").innerHTML = report.days.map((day) => {
      const height = Math.max(10, Math.round(number(day.calories) / peakCalories * 10) * 10);
      return `<div class="trend-column" title="${escapeHtml(day.date)} · ${fmt(day.calories)} kcal">
        <span class="trend-bar trend-${height}"></span><small>${escapeHtml(day.date.slice(-2))}</small></div>`;
    }).join("");
    $("#weight-progress").innerHTML = report.weightHistory.length
      ? report.weightHistory.map((entry) => `<tr><td>${escapeHtml(entry.date)}</td><td>${fmt(entry.weightKg)} kg</td></tr>`).join("")
      : '<tr><td colspan="2">No weight entries for this period.</td></tr>';
    return true;
  } catch (error) {
    showNotice($("#analytics-message"), error.message);
    return false;
  }
}

async function loadRecommendations() {
  try {
    const groups = await api("/recommendations");
    $("#recommendations").innerHTML = groups.length
      ? groups.map((group) => `<article class="card recommendation-card">
          <span class="eyebrow">${escapeHtml(group.title)}</span><p class="muted">${escapeHtml(group.reason)}</p>
          <ul>${group.foods.map((food) => `<li><strong>${escapeHtml(food.name)}</strong>
            <span>${fmt(food.caloriesPer100g)} kcal · ${fmt(food.proteinPer100g)} g protein / 100 g</span></li>`).join("")}</ul>
        </article>`).join("")
      : '<article class="card recommendation-card"><p class="muted">No suggestions right now. Complete your profile and set targets to get preference-aware options.</p></article>';
  } catch (error) {
    $("#recommendations").innerHTML = `<article class="card recommendation-card"><p class="notice">${escapeHtml(error.message)}</p></article>`;
  }
}

function mealLabel(value) {
  return ({ BREAKFAST: "Breakfast", LUNCH: "Lunch", DINNER: "Dinner", SNACKS: "Snacks" })[value] || value;
}

function showNotice(element, message, success = false) {
  element.textContent = message;
  element.classList.toggle("success", success);
}

async function loadFoods() {
  const params = new URLSearchParams();
  if ($("#library-search").value.trim()) params.set("name", $("#library-search").value.trim());
  if ($("#category-filter").value) params.set("category", $("#category-filter").value);
  if ($("#protein-filter").value) params.set("minimumProtein", $("#protein-filter").value);
  if ($("#calorie-filter").value) params.set("maximumCalories", $("#calorie-filter").value);
  if ($("#serving-filter").value) params.set("servingSize", $("#serving-filter").value);
  if ($("#sort-filter").value) {
    params.set("sort", $("#sort-filter").value);
    params.set("order", $("#sort-order").value);
  }
  try {
    const foods = await api(`/foods?${params}`);
    $("#food-table").innerHTML = foods.map((food) => `<tr>
      <td>${escapeHtml(food.name)}</td><td><span class="food-category">${escapeHtml(food.category)}</span></td>
      <td>${fmt(food.caloriesPer100g)} kcal</td><td>${fmt(food.proteinPer100g)} g</td>
      <td>${fmt(food.carbohydratesPer100g)} g</td><td>${fmt(food.fatPer100g)} g</td>
      <td class="food-actions"><button type="button" class="mini-button" data-edit-food="${food.id}">Edit</button>
      <button type="button" class="mini-button danger" data-delete-food="${food.id}">Delete</button></td></tr>`).join("");
    $("#food-empty").classList.toggle("hidden", foods.length > 0);
    $("#food-table").querySelectorAll("[data-edit-food]").forEach((button) => {
      button.addEventListener("click", () => {
        const food = foods.find((item) => item.id === Number(button.dataset.editFood));
        if (food) editFood(food);
      });
    });
    $("#food-table").querySelectorAll("[data-delete-food]").forEach((button) => {
      button.addEventListener("click", () => deleteFood(Number(button.dataset.deleteFood)));
    });
  } catch (error) {
    $("#food-table").innerHTML = `<tr><td colspan="7">${escapeHtml(error.message)}</td></tr>`;
  }
}

async function loadHistory() {
  try {
    const [foodEntries, waterEntries] = await Promise.all([
      api("/history?limit=100"),
      api("/water/history?limit=100")
    ]);
    $("#food-history").innerHTML = foodEntries.map((entry) => `<tr>
      <td>${escapeHtml(entry.consumedAt.slice(0, 10))}</td><td>${escapeHtml(entry.food)}</td>
      <td>${escapeHtml(mealLabel(entry.meal))}</td><td>${fmt(entry.quantityGrams)} g</td>
      <td>${fmt(entry.calories)} kcal</td></tr>`).join("");
    $("#water-history").innerHTML = waterEntries.map((entry) => `<tr>
      <td>${escapeHtml(entry.consumedAt.replace("T", " ").slice(0, 16))}</td>
      <td>${fmt(entry.millilitres)} ml</td></tr>`).join("");
    $("#food-history-empty").classList.toggle("hidden", foodEntries.length > 0);
    $("#water-history-empty").classList.toggle("hidden", waterEntries.length > 0);
    return true;
  } catch (error) {
    showNotice($("#history-message"), error.message);
    return false;
  }
}

async function findMealFoods() {
  const query = $("#meal-search").value.trim();
  selectedFood = null;
  $("#selected-food").classList.add("hidden");
  if (!query) {
    $("#food-results").classList.add("hidden");
    return;
  }
  try {
    const foods = await api(`/foods?name=${encodeURIComponent(query)}`);
    const results = $("#food-results");
    results.innerHTML = foods.slice(0, 8).map((food) =>
      `<button class="food-result" type="button" data-food-id="${food.id}"><span>${escapeHtml(food.name)}</span><small>${fmt(food.caloriesPer100g)} kcal / 100g</small></button>`
    ).join("");
    results.classList.toggle("hidden", foods.length === 0);
    results.querySelectorAll("[data-food-id]").forEach((button) => button.addEventListener("click", () => {
      selectedFood = foods.find((food) => food.id === Number(button.dataset.foodId));
      $("#meal-search").value = selectedFood.name;
      $("#selected-food").textContent = `${selectedFood.name} · ${fmt(selectedFood.caloriesPer100g)} kcal per 100g`;
      $("#selected-food").classList.remove("hidden");
      const portions = [{ value: "100", label: "100 grams", grams: 100 }];
      if (selectedFood.cupGrams) portions.push({ value: "cup", label: "1 cup", grams: selectedFood.cupGrams });
      if (selectedFood.pieceGrams) portions.push({ value: "piece", label: "1 piece", grams: selectedFood.pieceGrams });
      if (selectedFood.servingGrams) portions.push({ value: "serving", label: "1 serving", grams: selectedFood.servingGrams });
      $("#meal-serving").replaceChildren(...portions.map((portion) => {
        const option = new Option(`${portion.label} · ${fmt(portion.grams)} g`, portion.value);
        option.dataset.grams = portion.grams;
        return option;
      }));
      $("#meal-serving-field").classList.remove("hidden");
      results.classList.add("hidden");
    }));
  } catch (error) {
    showNotice($("#meal-message"), error.message);
  }
}

$("#auth-switch").addEventListener("click", () => {
  setAuthMode($("#auth-form").dataset.mode !== "register");
});

$("#auth-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  showAuthError();
  const form = new FormData(event.currentTarget);
  const mode = event.currentTarget.dataset.mode || "login";
  try {
    currentUser = await api(`/${mode}`, {
      method: "POST",
      body: JSON.stringify({
        name: form.get("name"),
        email: form.get("email"),
        password: form.get("password")
      })
    });
    $("#auth-form").reset();
    showApp();
  } catch (error) {
    showAuthError(error.message);
  }
});

$("#logout-button").addEventListener("click", async () => {
  await api("/logout", { method: "POST", body: "{}" });
  clearInterval(dashboardTimer);
  currentUser = null;
  latestHealthAnalysis = null;
  latestDashboard = null;
  $("#health-profile-form").reset();
  $("#target-form").reset();
  $("#health-analysis").innerHTML = '<p class="muted">Save your profile to see BMI, BMR, TDEE, and personalized target suggestions.</p>';
  $("#health-comparison").replaceChildren();
  $("#apply-health-targets").disabled = true;
  delete $("#apply-health-targets").dataset.targets;
  $("#app-view").classList.add("hidden");
  $("#auth-view").classList.remove("hidden");
  $("#auth-form").reset();
  setAuthMode(false);
});

$("#report-date").addEventListener("change", refreshDashboard);
$("#report-date").addEventListener("change", refreshAnalytics);
$("#analytics-period").addEventListener("change", refreshAnalytics);
$("#weight-goal").addEventListener("change", updateGoalWeightField);
$("#regenerate-diet-plan").addEventListener("click", () => loadDietPlan(true));
$("#diet-plan-days").addEventListener("click", async (event) => {
  const button = event.target.closest("[data-complete-meal]");
  if (!button) return;
  const completed = button.dataset.completed !== "true";
  try {
    await api(`/diet-plan/meals/${button.dataset.completeMeal}`, {
      method: "PUT",
      body: JSON.stringify({ completed })
    });
    const [planUpdated, dashboardUpdated] = await Promise.all([
      loadDietPlan(), refreshDashboard(), loadHistory(), refreshAnalytics()
    ]);
    if (planUpdated && dashboardUpdated) {
      showNotice($("#diet-plan-message"), completed
        ? "Meal completed and added to your progress and daily plate."
        : "Meal removed from your progress and daily plate.", true);
    }
  } catch (error) {
    showNotice($("#diet-plan-message"), error.message);
  }
});
$("#library-search").addEventListener("input", loadFoods);
$("#category-filter").addEventListener("change", loadFoods);
$("#calorie-filter").addEventListener("input", () => {
  clearTimeout(searchTimer);
  searchTimer = setTimeout(loadFoods, 250);
});
$("#serving-filter").addEventListener("change", loadFoods);
$("#sort-filter").addEventListener("change", loadFoods);
$("#sort-order").addEventListener("change", loadFoods);
$("#low-calorie-filter").addEventListener("click", () => {
  $("#calorie-filter").value = 100;
  loadFoods();
});
$("#protein-filter").addEventListener("input", () => {
  clearTimeout(searchTimer);
  searchTimer = setTimeout(loadFoods, 250);
});
$("#meal-search").addEventListener("input", () => {
  clearTimeout(searchTimer);
  searchTimer = setTimeout(findMealFoods, 220);
});

$("#meal-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const formElement = event.currentTarget;
  if (!selectedFood) {
    showNotice($("#meal-message"), "Choose a food from the search results first.");
    return;
  }
  const form = new FormData(event.currentTarget);
  const selectedPortion = $("#meal-serving").selectedOptions[0];
  try {
    await api("/consumptions", {
      method: "POST",
      body: JSON.stringify({
        foodId: selectedFood.id,
        meal: form.get("meal"),
        quantityGrams: Number(form.get("quantityGrams")) * Number(selectedPortion.dataset.grams)
      })
    });
    formElement.reset();
    $("#meal-search").value = "";
    $("#selected-food").classList.add("hidden");
    $("#meal-serving-field").classList.add("hidden");
    selectedFood = null;
    showNotice($("#meal-message"), "Meal added to your day. Nice work!", true);
    refreshDashboard();
    loadDietPlan();
    refreshAnalytics();
    loadRecommendations();
  } catch (error) {
    showNotice($("#meal-message"), error.message);
  }
});

$("#water-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const formElement = event.currentTarget;
  const form = new FormData(formElement);
  try {
    await api("/water", {
      method: "POST",
      body: JSON.stringify({ millilitres: Number(form.get("millilitres")) })
    });
    formElement.reset();
    showNotice($("#water-message"), "Water added. Keep listening to your body.", true);
    refreshDashboard();
    refreshAnalytics();
  } catch (error) {
    showNotice($("#water-message"), error.message);
  }
});

$("#water-target-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const form = new FormData(event.currentTarget);
  try {
    await api("/water-target", {
      method: "PUT",
      body: JSON.stringify({ millilitres: Number(form.get("millilitres")) })
    });
    showNotice($("#water-target-message"), "Daily water goal saved.", true);
    refreshDashboard();
  } catch (error) {
    showNotice($("#water-target-message"), error.message);
  }
});

$("#target-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const form = new FormData(event.currentTarget);
  const target = Object.fromEntries([...form.entries()].map(([key, value]) => [key, Number(value)]));
  try {
    await api("/targets", { method: "PUT", body: JSON.stringify(target) });
    showNotice($("#target-message"), "Daily goals saved.", true);
    refreshDashboard();
    refreshAnalytics();
    loadRecommendations();
  } catch (error) {
    showNotice($("#target-message"), error.message);
  }
});

$("#health-profile-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const form = new FormData(event.currentTarget);
  const profile = {
    age: Number(form.get("age")),
    sex: form.get("sex"),
    heightCm: Number(form.get("heightCm")),
    weightKg: Number(form.get("weightKg")),
    activityLevel: form.get("activityLevel"),
    dietaryPreference: form.get("dietaryPreference"),
    weightGoal: form.get("weightGoal"),
    goalWeightKg: form.get("goalWeightKg") ? Number(form.get("goalWeightKg")) : null
  };
  try {
    const analysis = await api("/health-profile", {
      method: "PUT",
      body: JSON.stringify(profile)
    });
    renderHealthAnalysis(analysis);
    showNotice($("#health-profile-message"), "Health profile saved. Estimates updated.", true);
    loadDietPlan();
    refreshAnalytics();
    loadRecommendations();
  } catch (error) {
    showNotice($("#health-profile-message"), error.message);
  }
});

$("#apply-health-targets").addEventListener("click", async (event) => {
  try {
    const target = JSON.parse(event.currentTarget.dataset.targets);
    $("#target-form").closest("details").open = true;
    await api("/targets", { method: "PUT", body: JSON.stringify(target) });
    for (const field of ["calories", "protein", "carbohydrates", "fat"]) {
      $("#target-form").elements[field].value = target[field];
    }
    showNotice($("#target-message"), "Suggested daily targets applied.", true);
    refreshDashboard();
    refreshAnalytics();
    loadRecommendations();
  } catch (error) {
    showNotice($("#health-profile-message"), error.message);
  }
});

$("#add-food-toggle").addEventListener("click", () => {
  const panel = $("#add-food-panel");
  if (editingFoodId) resetFoodEditor();
  panel.classList.toggle("hidden");
  if (!panel.classList.contains("hidden")) panel.scrollIntoView({ behavior: "smooth", block: "nearest" });
});

function editFood(food) {
  editingFoodId = food.id;
  const form = $("#add-food-form");
  for (const field of ["name", "category", "caloriesPer100g", "proteinPer100g",
    "carbohydratesPer100g", "fatPer100g", "cupGrams", "pieceGrams", "servingGrams"]) {
    form.elements[field].value = food[field] ?? "";
  }
  $("#food-form-title").textContent = `Edit ${food.name}`;
  form.querySelector('button[type="submit"]').innerHTML = "Update food <span>→</span>";
  $("#cancel-food-edit").classList.remove("hidden");
  $("#add-food-panel").classList.remove("hidden");
  $("#add-food-panel").scrollIntoView({ behavior: "smooth", block: "nearest" });
}

function resetFoodEditor() {
  editingFoodId = null;
  $("#add-food-form").reset();
  $("#food-form-title").textContent = "Add a food to your library";
  $("#add-food-form").querySelector('button[type="submit"]').innerHTML = "Save food <span>→</span>";
  $("#cancel-food-edit").classList.add("hidden");
}

async function deleteFood(id) {
  if (!window.confirm("Delete this food from the active library?")) return;
  try {
    await api(`/foods/${id}`, { method: "DELETE" });
    showNotice($("#add-food-message"), "Food removed from the library.", true);
    loadFoods();
  } catch (error) {
    showNotice($("#add-food-message"), error.message);
  }
}

$("#cancel-food-edit").addEventListener("click", resetFoodEditor);

$("#add-food-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const formElement = event.currentTarget;
  const form = new FormData(formElement);
  const body = Object.fromEntries(form.entries());
  for (const field of ["caloriesPer100g", "proteinPer100g", "carbohydratesPer100g", "fatPer100g"]) {
    body[field] = Number(body[field]);
  }
  for (const field of ["cupGrams", "pieceGrams", "servingGrams"]) {
    body[field] = body[field] ? Number(body[field]) : null;
  }
  try {
    const wasEditing = editingFoodId !== null;
    await api(editingFoodId ? `/foods/${editingFoodId}` : "/foods", {
      method: editingFoodId ? "PUT" : "POST",
      body: JSON.stringify(body)
    });
    resetFoodEditor();
    showNotice($("#add-food-message"), wasEditing ? "Food updated." : "Food saved to your library.", true);
    loadFoods();
  } catch (error) {
    showNotice($("#add-food-message"), error.message);
  }
});

$("#export-report").addEventListener("click", async () => {
  try {
    const response = await fetch(`/api/reports/export?date=${encodeURIComponent($("#report-date").value)}`, {
      credentials: "same-origin"
    });
    if (!response.ok) {
      const result = await response.json();
      throw new Error(result.error || "Could not export this report.");
    }
    const link = document.createElement("a");
    link.href = URL.createObjectURL(await response.blob());
    link.download = `nutritrack-report-${$("#report-date").value}.csv`;
    link.click();
    URL.revokeObjectURL(link.href);
    showNotice($("#export-message"), "Report downloaded.", true);
  } catch (error) {
    showNotice($("#export-message"), error.message);
  }
});

$("#import-report-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const formElement = event.currentTarget;
  const file = formElement.elements.file.files[0];
  if (!file) return;
  try {
    const result = await api(`/reports/import?filename=${encodeURIComponent(file.name)}`, {
      method: "POST",
      headers: { "Content-Type": "text/csv" },
      body: await file.text()
    });
    formElement.reset();
    showNotice($("#import-message"), result.alreadyImported
      ? `This report was already imported (${result.importedRecords} records).`
      : `Imported ${result.importedRecords} food records.`, true);
    refreshDashboard();
    refreshAnalytics();
    loadHistory();
  } catch (error) {
    showNotice($("#import-message"), error.message);
  }
});

$("#refresh-history").addEventListener("click", loadHistory);

setAuthMode(false);
bootstrap();
