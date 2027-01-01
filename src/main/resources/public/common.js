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

const root = document.documentElement;
root.dataset.faith = localStorage.getItem("faith") ?? "on";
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

// Petals that fall once, for good moments
function dropPetals(count = 40) {
  const petals = element("div", undefined, "petals");
  petals.setAttribute("aria-hidden", "true");
  for (let i = 0; i < count; i++) {
    const petal = element("i");
    petal.style.left = `${Math.random() * 100}%`;
    petal.style.animationDelay = `${Math.random() * 1.5}s`;
    petal.style.animationDuration = `${4 + Math.random() * 3}s`;
    petals.append(petal);
  }
  document.body.append(petals);
  setTimeout(() => petals.remove(), 9000);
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
    if (!await updateGoal(goal, { done: !goal.done })) return;
    if (!goal.done) dropPetals(24);
    onChange();
  });
  const area = element("small", goal.area);
  area.dataset.area = goal.area;
  item.append(tick, area);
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

// A bar that fills up
function meter(value, max) {
  const bar = element("div", undefined, "meter");
  const fill = element("i");
  fill.style.width = `${Math.min(100, max > 0 ? (value / max) * 100 : 0)}%`;
  bar.append(fill);
  bar.setAttribute("aria-hidden", "true"); // the numbers are always written beside it
  return bar;
}

// Areas take the seven area colours from colours.css, in the order of this year's plan
async function colourAreas() {
  const pillars = await getJson(`/years/${year}/pillars`, []);
  const sheet = document.head.appendChild(document.createElement("style")).sheet;
  pillars.forEach((pillar, i) => sheet.insertRule(
    `[data-area="${CSS.escape(pillar.area)}"] { --area: var(--area-${i % 7 + 1}); }`));
}

// ---------- menu ----------

// Every page in the app, grouped. A new page only needs a line here.
const MENU = [
  ["Today", [["/", "Overview"], ["/planner.html", "Planner"], ["/habits.html", "Habits"], ["/journal.html", "Journal"]]],
  ["Life", [["/faith.html", "Faith"], ["/career.html", "Career"], ["/finances.html", "Finances"], ["/wellbeing.html", "Wellbeing"]]],
  ["Review", [["/goals.html", "Goals"], ["/reflect.html", "Monthly"], ["/reviews.html", "Reviews"], ["/progress.html", "Progress"]]],
  ["Setup", [["/setup.html", "Year setup"], ["/me.html", "Account"], ["/people.html", "Invite people"]]],
];

function navButton(text) {
  const button = element("button", text, "nav-button");
  button.type = "button";
  return button;
}

function buildMenu() {
  const nav = document.querySelector("nav");
  const name = element("strong", "Bloom365");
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
      if (path === "/faith.html") link.className = "faith";
      if (path === "/people.html") link.hidden = true; // shown once we know who this is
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
  const themes = navButton("Themes");
  themes.id = "themes";
  themes.dataset.icon = "palette";
  themes.setAttribute("aria-expanded", "false");
  const colours = colourPicker();
  colours.hidden = true;
  themes.addEventListener("click", () => {
    colours.hidden = !colours.hidden;
    themes.setAttribute("aria-expanded", !colours.hidden);
    if (!colours.hidden) colours.scrollIntoView({ block: "nearest" });
  });
  const logout = element("form");
  logout.method = "post";
  logout.action = "/logout";
  const out = element("button", "Log out", "nav-button");
  out.dataset.icon = "leave";
  logout.append(out);
  const logo = element("i", undefined, "logo");
  logo.setAttribute("aria-hidden", "true");
  nav.replaceChildren(logo, name, open, picker, links, principle, theme, themes, colours, logout);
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
    // Someone can leave, or invite people, before starting a year
    if (["/setup.html", "/me.html", "/people.html"].includes(location.pathname)) return;
    if (years.length === 0) {
      welcome();
      return;
    }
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
  if (location.pathname === "/" || location.pathname === "/index.html") await showNextStep();
}

// ---------- the colours someone chose ----------

const COLOURS = ["ember", "dusk", "bloom", "ocean", "forest"];

// Kept in the browser too, so the next page opens in the right colours
function useColours(name) {
  root.dataset.colours = name;
  localStorage.setItem("colours", name);
}

function showChosenColours() {
  for (const b of document.querySelectorAll(".colours button")) {
    b.setAttribute("aria-pressed", b.querySelector("i").dataset.colours === root.dataset.colours);
  }
}

// A row of buttons. Choosing one changes the page at once and saves it for your other devices.
function colourPicker() {
  const group = element("fieldset", undefined, "colours");
  group.append(element("legend", "Your colours"));
  for (const name of COLOURS) {
    const button = element("button");
    button.type = "button";
    const swatch = element("i");
    swatch.dataset.colours = name;
    button.append(swatch, element("span", name[0].toUpperCase() + name.slice(1)));
    button.setAttribute("aria-pressed", root.dataset.colours === name);
    button.addEventListener("click", () => {
      useColours(name);
      showChosenColours();
      sendJson("PUT", "/profile/colours", { colours: name });
    });
    group.append(button);
  }
  return group;
}

// Shows or hides the devotional and the Faith page. Kept in the browser too, like the colours.
function useFaith(wanted) {
  root.dataset.faith = wanted ? "on" : "off";
  localStorage.setItem("faith", root.dataset.faith);
}

const showsFaith = () => root.dataset.faith === "on";

// Picks up choices made on another device
async function loadChoices() {
  const profile = await getJson("/profile", null);
  if (!profile) return;
  useFaith(profile.faith);
  if (profile.colours === root.dataset.colours) return;
  useColours(profile.colours);
  showChosenColours();
}

// Before the first year exists there is nothing to fill in, so show only how to begin
function welcome() {
  const card = element("section", undefined, "panel welcome");
  const steps = element("ol");
  for (const [title, detail] of [
    ["Start your year", "Your name, then one button. Everything else is optional."],
    ["Add your areas", "The parts of life you care about, like Health or Study."],
    ["Add a goal or two", "Then check in each day. It takes under two minutes."],
  ]) {
    const step = element("li");
    step.append(element("strong", title), element("span", detail));
    steps.append(step);
  }
  const about = element("form", undefined, "fields");
  const name = element("input");
  name.maxLength = 40;
  name.required = true;
  name.autocomplete = "given-name";
  const birthday = element("input");
  birthday.type = "date";
  birthday.min = "1900-01-01";
  birthday.max = realToday;
  const nameLabel = element("label", "Your name ");
  nameLabel.append(name);
  const birthdayLabel = element("label", "Your birthday (optional) ");
  birthdayLabel.append(birthday);
  const faith = element("input");
  faith.type = "checkbox";
  const faithLabel = element("label");
  faithLabel.append(faith, " Include devotionals and a Faith page");
  const faithChoice = element("fieldset");
  faithChoice.append(element("legend", "Faith (optional)"), faithLabel);
  const start = element("button", "Start my year", "button-link");
  const message = element("p");
  message.setAttribute("role", "status");
  about.append(nameLabel, birthdayLabel, faithChoice, colourPicker(), start);
  about.addEventListener("submit", async (event) => {
    event.preventDefault();
    start.disabled = true;
    const saved = await sendJson("PUT", "/profile", { name: name.value, birthday: birthday.value || null, faith: faith.checked })
      && await sendJson("POST", "/years", {
      year: Number(year), from: null,
      words: false, areas: false, goals: false, schedule: false, habits: false, categories: false,
    });
    if (saved) {
      useFaith(faith.checked);
      location.href = `/setup.html?year=${year}`;
      return;
    }
    start.disabled = false;
    message.textContent = "That didn’t work. Please try again.";
  });
  card.append(element("h1", "Welcome to Bloom365"), element("p", "This is your space to plan a year and see it add up."), steps, about, message);
  document.body.classList.add("first-run");
  document.querySelector("main").prepend(card);
}

// Points at whatever is still missing, and goes away by itself
async function showNextStep() {
  const pillars = await getJson(`/years/${year}/pillars`, null);
  if (!pillars) return;
  const profile = await getJson("/profile", null);
  let next;
  if (profile && !profile.name) next = ["Tell me your name and birthday, so I can greet you.", "Add them", "/setup.html"];
  else if (pillars.length === 0) next = ["Next: add your areas, so you have something to check in on.", "Add areas", "/setup.html"];
  else if ((await getJson(`/years/${year}/goals`, null))?.length === 0) next = ["Next: add a goal or two.", "Add a goal", "/goals.html"];
  if (!next) return;
  const notice = element("p", `${next[0]} `, "panel notice");
  const link = element("a", next[1]);
  link.href = next[2] + location.search;
  notice.append(link);
  document.querySelector("main").prepend(notice);
}

// Who is signed in, and whether they run the app
const me = getJson("/me", {});
me.then((person) => {
  document.querySelector('nav a[href^="/people.html"]').hidden = !person.runsTheApp;
});

buildMenu();
fillMenu();
colourAreas();
loadChoices();

// ---------- light and dark mode ----------

const themeButton = byId("theme");

function currentTheme() {
  if (root.dataset.theme) return root.dataset.theme;
  return matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark";
}

function showThemeButton() {
  themeButton.textContent = currentTheme() === "dark" ? "Light mode" : "Dark mode";
  themeButton.dataset.icon = currentTheme() === "dark" ? "sun" : "moon";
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
