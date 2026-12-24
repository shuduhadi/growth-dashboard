// Shared by every page: dates, small helpers, and light and dark mode

// "today" is the real date, or ?date=2027-01-14 for testing
const isoDate = (d) => d.toLocaleDateString("en-CA"); // YYYY-MM-DD
const toDate = (iso) => new Date(`${iso}T00:00`);
const query = new URLSearchParams(location.search);
const realToday = query.get("date") || isoDate(new Date());
// The year switcher adds ?year=. A past year opens on its last day, a later one on its first.
const year = query.get("year") || realToday.slice(0, 4);
const isThisYear = year === realToday.slice(0, 4);
const today = isThisYear ? realToday : year < realToday.slice(0, 4) ? `${year}-12-31` : `${year}-01-01`;
const thisMonth = Number(today.slice(5, 7));

const addDays = (iso, days) => {
  const d = toDate(iso);
  d.setDate(d.getDate() + days);
  return isoDate(d);
};
const mondayOf = (iso) => addDays(iso, -((toDate(iso).getDay() + 6) % 7));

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
function goalItem(goal, onChange, extra) {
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
  extra?.(item, goal);
  return item;
}

// Goals from earlier months that are not done yet
const isLeftOver = (goal) => goal.month !== null && goal.month < thisMonth && !goal.done;

// Unfinished goals from last year's plan, so December isn't forgotten
async function lastYearOpen() {
  const goals = await getJson(`/years/${year - 1}/goals`, []);
  return goals.filter((g) => !g.done && !g.carried);
}

// ---------- menu ----------

// Every page in the app, grouped. A new page only needs a line here.
const MENU = [
  ["Today", [["/", "Overview"], ["/planner.html", "Planner"], ["/habits.html", "Habits"], ["/journal.html", "Journal"]]],
  ["Life", [["/faith.html", "Faith"], ["/career.html", "Career"], ["/finances.html", "Finances"], ["/wellbeing.html", "Wellbeing"]]],
  ["Review", [["/goals.html", "Goals"], ["/reflect.html", "Monthly"], ["/reviews.html", "Reviews"], ["/progress.html", "Progress"]]],
  ["Setup", [["/setup.html", "Year setup"]]],
];

function navButton(text) {
  const button = element("button", text, "nav-button");
  button.type = "button";
  return button;
}

function buildMenu() {
  const nav = document.querySelector("nav");
  const name = element("strong", "Growth");
  name.id = "year-title";

  const open = navButton("Menu");
  open.id = "menu";
  open.setAttribute("aria-expanded", "false");

  const picker = element("select");
  picker.id = "year-picker";
  picker.setAttribute("aria-label", "Year");

  const links = element("div", undefined, "links");
  const here = location.pathname === "/index.html" ? "/" : location.pathname;
  for (const [group, pages] of MENU) {
    links.append(element("h3", group));
    for (const [path, label] of pages) {
      const link = element("a", label);
      link.href = path + location.search;
      if (path === here) link.setAttribute("aria-current", "page");
      links.append(link);
    }
  }
  open.addEventListener("click", () => {
    open.setAttribute("aria-expanded", nav.classList.toggle("open"));
  });

  const principle = element("p");
  principle.id = "principle";
  const theme = navButton("");
  theme.id = "theme";
  const logout = element("form");
  logout.method = "post";
  logout.action = "/logout";
  const out = element("button", "Log out", "nav-button");
  logout.append(out);
  nav.replaceChildren(name, open, picker, links, principle, theme, logout);
}

async function fillMenu() {
  const years = await getJson("/years", []);
  const picker = byId("year-picker");
  for (const y of [...new Set([...years.map(String), year])].sort()) {
    picker.add(new Option(y, y, false, y === year));
  }
  picker.addEventListener("change", () => {
    const next = new URLSearchParams(location.search);
    next.set("year", picker.value);
    location.search = next;
  });

  if (!years.map(String).includes(year)) {
    if (location.pathname === "/setup.html") return;
    const notice = element("p", `There is no ${year} plan yet. Pick another year in the menu, or `, "panel notice");
    const link = element("a", "start one");
    link.href = "/setup.html";
    notice.append(link, ".");
    document.querySelector("main").prepend(notice);
    return;
  }
  const plan = await getJson(`/years/${year}`, null);
  if (plan?.title) byId("year-title").textContent = plan.title;
  byId("principle").textContent = plan?.principle ?? "";
}

buildMenu();
fillMenu();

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
