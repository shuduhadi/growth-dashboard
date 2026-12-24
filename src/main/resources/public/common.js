// Shared by every page: dates, small helpers, and light and dark mode

// "today" is the real date, or ?date=2027-01-14 for testing
const isoDate = (d) => d.toLocaleDateString("en-CA"); // YYYY-MM-DD
const toDate = (iso) => new Date(`${iso}T00:00`);
const today = new URLSearchParams(location.search).get("date") || isoDate(new Date());
const year = today.slice(0, 4);
const thisMonth = Number(today.slice(5, 7));

const byId = (id) => document.getElementById(id);
const monthName = (month) => new Date(2000, month - 1).toLocaleDateString("en-ZA", { month: "long" });

async function getJson(url, fallback) {
  const response = await fetch(url);
  if (response.status === 401) location.href = "/login.html";
  return response.ok ? response.json() : fallback;
}

// Sends JSON and returns true if it was saved
async function sendJson(method, url, body) {
  try {
    const response = await fetch(url, {
      method,
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
    if (response.status === 401) location.href = "/login.html";
    return response.ok;
  } catch {
    return false; // the server can't be reached
  }
}

function element(tag, text, className) {
  const el = document.createElement(tag);
  if (text !== undefined) el.textContent = text; // never innerHTML: notes are typed in by a person
  if (className) el.className = className;
  return el;
}

// ---------- goals, used on both pages ----------

const updateGoal = (goal, changes) => {
  const { pillarId, month, title, done, dropped } = { ...goal, ...changes };
  return sendJson("PUT", `/goals/${goal.id}`, { pillarId, month, title, done, dropped });
};

// One goal with a tick box. onChange runs after it saves.
function goalItem(goal, onChange) {
  const item = element("li", undefined, "goal");
  const tick = element("button", undefined, "tick");
  tick.type = "button";
  tick.setAttribute("role", "checkbox");
  tick.setAttribute("aria-checked", goal.done);
  tick.append(element("i"), element("span", goal.title));
  tick.addEventListener("click", async () => {
    if (await updateGoal(goal, { done: !goal.done })) onChange();
  });
  item.append(tick, element("small", goal.area));
  return item;
}

// Goals from earlier months that are not done yet
const isLeftOver = (goal) => goal.month !== null && goal.month < thisMonth && !goal.done;

// Unfinished goals from last year's plan, so December isn't forgotten
async function lastYearOpen() {
  const goals = await getJson(`/years/${year - 1}/goals`, []);
  return goals.filter((g) => !g.done);
}

// ---------- light and dark mode ----------

const root = document.documentElement;
const themeButton = byId("theme");

function currentTheme() {
  if (root.dataset.theme) return root.dataset.theme;
  return matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark";
}

function showThemeButton() {
  themeButton.textContent = currentTheme() === "dark" ? "Light mode" : "Dark mode";
}

function switchTheme() {
  root.dataset.theme = currentTheme() === "dark" ? "light" : "dark";
  localStorage.setItem("theme", root.dataset.theme);
  showThemeButton();
}

themeButton.addEventListener("click", () => {
  const lessMotion = matchMedia("(prefers-reduced-motion: reduce)").matches;
  if (document.startViewTransition && !lessMotion) {
    document.startViewTransition(switchTheme); // fades between the two
  } else {
    switchTheme();
  }
});
showThemeButton();

// Keep ?date= when moving between pages, so testing stays on the same day
for (const link of document.querySelectorAll("nav a")) link.search = location.search;