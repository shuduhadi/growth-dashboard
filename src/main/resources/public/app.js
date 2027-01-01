const monthStart = `${today.slice(0, 7)}-01`;

const devotional = byId("devotional");
const minutes = byId("minutes");
const slider = byId("slider");
const note = byId("note");
const save = byId("save");
const message = byId("message");

let pillars = [];
let checkIns = [];        // this month, plus the last 7 days
let selectedDate = today; // the day the form is showing
let pillarId = null;
let range = "month";

// ---------- small helpers ----------

function formatMinutes(total) {
  const h = Math.floor(total / 60);
  const m = total % 60;
  if (h && m) return `${h}h ${m}m`;
  return h ? `${h}h` : `${m}m`;
}

const formatDay = (iso, options) => toDate(iso).toLocaleDateString("en-ZA", options);

// ---------- check-in form ----------

function showPillars() {
  const box = byId("pillars");
  box.replaceChildren();
  if (pillars.length === 0) box.textContent = "No areas yet. Add them in Year setup.";

  for (const pillar of pillars) {
    const chip = element("button", pillar.area);
    chip.type = "button";
    chip.dataset.id = pillar.id;
    chip.dataset.area = pillar.area;
    chip.addEventListener("click", () => {
      choosePillar(pillar.id === pillarId ? null : pillar.id);
      markUnsaved();
    });
    box.append(chip);
  }
}

function choosePillar(id) {
  pillarId = id;
  for (const chip of byId("pillars").querySelectorAll("button")) {
    chip.setAttribute("aria-pressed", Number(chip.dataset.id) === id);
  }
  showChosenBar();
}

function setMinutes(value) {
  minutes.value = value;
  slider.value = value;
  fitMinutes();
}

// Fills the slider, and keeps the word "minutes" close to the number
function fitMinutes() {
  minutes.style.width = `${Math.max(minutes.value.length, 1) + 0.2}ch`;
  slider.style.setProperty("--fill", `${(slider.value / slider.max) * 100}%`);
}

function markUnsaved() {
  save.classList.remove("saved");
  save.textContent = selectedDate === today && isThisYear ? "Save today" : "Save this day";
  message.textContent = "";
}

async function openDay(date) {
  selectedDate = date;
  const saved = await getJson(`/check-ins/${date}`, null);

  byId("form-title").textContent = date === today && isThisYear
    ? "Today’s check-in"
    : formatDay(date, { weekday: "long", day: "numeric", month: "long" });
  devotional.setAttribute("aria-checked", saved?.devotional ?? false);
  choosePillar(saved?.pillarId ?? null);
  setMinutes(saved?.minutes ?? 0);
  note.value = saved?.note ?? "";

  markUnsaved();
  showCalendar();
}

async function saveDay(event) {
  event.preventDefault();
  message.textContent = "Saving...";

  const saved = await sendJson("PUT", `/check-ins/${selectedDate}`, {
    devotional: devotional.getAttribute("aria-checked") === "true",
    pillarId,
    minutes: Number(minutes.value),
    note: note.value.trim() || null,
  });
  if (!saved) {
    message.textContent = "That didn’t save. Is the server running?";
    return;
  }

  await loadNumbers();
  save.classList.add("saved");
  save.textContent = "Saved";
  message.textContent = selectedDate === today && isThisYear ? "That’s today done." : "Day filled in.";
}

// ---------- the rest of the page ----------

async function loadNumbers() {
  const weekStart = addDays(today, -6);
  const from = weekStart < monthStart ? weekStart : monthStart;
  checkIns = await getJson(`/check-ins?from=${from}&to=${today}`, []);

  const monthCheckIns = checkIns.filter((c) => c.date >= monthStart);
  const lastWeek = checkIns.filter((c) => c.date >= weekStart);

  byId("total-time").textContent = formatMinutes(monthCheckIns.reduce((sum, c) => sum + c.minutes, 0));
  byId("total-check-ins").textContent = monthCheckIns.length;
  byId("total-devotionals").textContent = monthCheckIns.filter((c) => c.devotional).length;
  byId("summary").textContent =
    `${formatDay(today, { weekday: "long", day: "numeric", month: "long" })}. ` +
    (lastWeek.length ? `You showed up ${lastWeek.length} of the last 7 days.` : "A good day to start.");

  showCalendar();
  showNotes();
  await loadChart();
}

function showCalendar() {
  const calendar = byId("calendar");
  calendar.replaceChildren(...["M", "T", "W", "T", "F", "S", "S"].map((d) => element("span", d)));

  const first = toDate(monthStart);
  const blanks = (first.getDay() + 6) % 7; // weeks start on Monday
  const days = new Date(first.getFullYear(), first.getMonth() + 1, 0).getDate();

  for (let i = 0; i < blanks; i++) calendar.append(element("span"));
  for (let day = 1; day <= days; day++) {
    const date = addDays(monthStart, day - 1);
    const done = checkIns.some((c) => c.date === date && c.devotional);
    const button = element("button", day);
    button.type = "button";
    button.disabled = date > today;
    button.classList.toggle("done", done);
    button.classList.toggle("today", date === today);
    button.setAttribute("aria-pressed", date === selectedDate && date !== today);
    button.setAttribute("aria-label",
      `${formatDay(date, { day: "numeric", month: "long" })}${done ? ", devotional done" : ""}`);
    button.addEventListener("click", () => openDay(date));
    calendar.append(button);
  }
}

function showNotes() {
  const withNotes = checkIns.filter((c) => c.note).reverse().slice(0, 4);
  const list = byId("notes");
  list.replaceChildren();
  if (withNotes.length === 0) list.append(element("li", "Notes from your check-ins will show up here."));

  for (const c of withNotes) {
    const item = element("li");
    item.append(element("time", formatDay(c.date, { weekday: "short", day: "numeric" })), element("span", c.note));
    list.append(item);
  }
}

async function loadGoals() {
  const goals = await getJson(`/years/${year}/goals`, []);
  const monthGoals = goals.filter((g) => g.month === thisMonth);
  const leftOver = goals.filter(isLeftOver).length + (await lastYearOpen()).length;

  byId("total-goals").textContent = `${monthGoals.filter((g) => g.done).length} of ${monthGoals.length}`;
  byId("goals-title").textContent = `${monthName(thisMonth)} goals`;
  byId("goals").replaceChildren(...monthGoals.map((goal) => goalItem(goal, loadGoals)));
  if (monthGoals.length === 0) byId("goals").append(element("li", "No goals for this month yet.", "empty"));

  const link = byId("left-over-link");
  link.hidden = leftOver === 0;
  link.search = location.search;
  link.textContent = `${leftOver} still open from before`;
}

async function loadChart() {
  const from = { month: monthStart, year: `${year}-01-01`, all: "2000-01-01" }[range];
  const areas = await getJson(`/time?from=${from}&to=${today}`, []);
  const chart = byId("chart");
  chart.replaceChildren();
  if (areas.length === 0) {
    chart.textContent = "Your time per area will show up here.";
    return;
  }

  // Round the top of the chart up to a whole hour
  const top = Math.max(60, Math.ceil(Math.max(...areas.map((a) => a.minutes)) / 60) * 60);
  const barSpace = 246; // pixels between the bottom line and the top line

  for (const part of [0, 0.5, 1]) {
    const line = element("div", undefined, "line");
    line.style.bottom = `${32 + part * barSpace}px`;
    line.append(element("span", formatMinutes(top * part)));
    chart.append(line);
  }

  const bars = element("div", undefined, "bars");
  for (const { area, minutes: spent } of areas) {
    const bar = element("div", undefined, "bar");
    bar.dataset.area = area;
    const fill = element("i");
    fill.style.height = `${(spent / top) * barSpace}px`;
    fill.style.setProperty("--share", `${(spent / top) * 100}%`); // used on phones
    bar.append(element("b", spent ? formatMinutes(spent) : ""), fill, element("span", area));
    bars.append(bar);
  }
  chart.append(bars);
  showChosenBar();
}

function showChosenBar() {
  const chosen = pillars.find((p) => p.id === pillarId)?.area;
  for (const bar of document.querySelectorAll(".bar")) {
    bar.classList.toggle("chosen", bar.dataset.area === chosen);
  }
}

// ---------- start ----------

devotional.addEventListener("click", () => {
  devotional.setAttribute("aria-checked", devotional.getAttribute("aria-checked") !== "true");
  markUnsaved();
});
slider.addEventListener("input", () => { setMinutes(slider.value); markUnsaved(); });
minutes.addEventListener("input", () => { slider.value = minutes.value; fitMinutes(); markUnsaved(); });
note.addEventListener("input", markUnsaved);
byId("form").addEventListener("submit", saveDay);

const tabs = document.querySelectorAll(".tabs button");
for (const tab of tabs) {
  tab.addEventListener("click", () => {
    range = tab.dataset.range;
    for (const t of tabs) t.setAttribute("aria-pressed", t === tab);
    loadChart();
  });
}

// Someone born on 29 February gets the 28th in other years
function isBirthday(birthday) {
  if (!birthday) return false;
  const year = Number(realToday.slice(0, 4));
  const leap = new Date(year, 1, 29).getDate() === 29;
  const day = birthday.slice(5) === "02-29" && !leap ? "02-28" : birthday.slice(5);
  return realToday.slice(5) === day;
}

// A note that stays for the day, and petals that fall once
function celebrate() {
  const note = element("p", "🎂 It’s your day. Enjoy it, and here’s to another year of blooming.", "panel notice birthday");
  document.querySelector("main").prepend(note);
  const petals = element("div", undefined, "petals");
  petals.setAttribute("aria-hidden", "true");
  for (let i = 0; i < 40; i++) {
    const petal = element("i");
    petal.style.left = `${Math.random() * 100}%`;
    petal.style.animationDelay = `${Math.random() * 3}s`;
    petal.style.animationDuration = `${4 + Math.random() * 3}s`;
    petals.append(petal);
  }
  document.body.append(petals);
  setTimeout(() => petals.remove(), 10000);
}

async function start() {
  const hour = new Date().getHours();
  const time = hour < 12 ? "Morning" : hour < 18 ? "Afternoon" : "Evening";
  const { name, birthday } = await getJson("/profile", { name: "", birthday: null });
  const birthdayToday = isBirthday(birthday);
  const hello = birthdayToday ? "Happy birthday" : time;
  byId("greeting").textContent = name ? `${hello}, ${name}` : hello;
  if (birthdayToday) celebrate();

  pillars = await getJson(`/years/${year}/pillars`, []);
  showPillars();
  await loadNumbers();
  await loadGoals();
  await openDay(today);
}

start();