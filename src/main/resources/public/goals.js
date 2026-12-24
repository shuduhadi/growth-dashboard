const form = byId("form");
const title = byId("title");
const message = byId("message");

let goals = [];
let lastYear = [];           // unfinished goals from the year before
let pillars = [];
let pillarId = null;
let shownMonth = thisMonth;  // the month in the list
let forWholeYear = false;    // the "By when?" choice

function chip(text, isOn, onClick) {
  const button = element("button", text);
  button.type = "button";
  button.setAttribute("aria-pressed", isOn);
  button.addEventListener("click", onClick);
  return button;
}

function showForm() {
  byId("pillars").replaceChildren(...pillars.map((pillar) =>
    chip(pillar.area, pillar.id === pillarId, () => { pillarId = pillar.id; showForm(); })));
  if (pillars.length === 0) byId("pillars").textContent = `There is no ${year} plan yet.`;

  byId("when").replaceChildren(
    chip(monthName(shownMonth), !forWholeYear, () => { forWholeYear = false; showForm(); }),
    chip(`All of ${year}`, forWholeYear, () => { forWholeYear = true; showForm(); }));
}

function fillList(id, items, emptyText) {
  byId(id).replaceChildren(...items.map((goal) => goalItem(goal, load)));
  if (items.length === 0) byId(id).append(element("li", emptyText, "empty"));
}

// An unfinished goal, with the choices for what happens to it
function leftOverItem(goal) {
  const item = element("li", undefined, "left-over");
  const choices = element("div", undefined, "chips");
  const choose = (text, changes) => chip(text, false, async () => {
    if (await updateGoal(goal, changes)) load();
  });
  // A goal from last year moves to the same area in this year's plan
  const fromLastYear = lastYear.includes(goal);
  const pillar = fromLastYear ? pillars.find((p) => p.area === goal.area) : null;
  const month = goal.month === null ? null : thisMonth;
  const move = chip(`Move to ${month === null ? year : monthName(month)}`, false, async () => {
    const moved = fromLastYear
      ? await sendJson("POST", `/goals/${goal.id}/carry`, { pillarId: pillar.id, month })
      : await updateGoal(goal, { month });
    if (moved) load();
  });
  if (!fromLastYear || pillar) choices.append(move);

  choices.append(
    choose("I did it", { done: true }),
    choose("Let it go", { dropped: true }));
  item.append(element("p", goal.title), element("small", `${goal.month === null ? "All of" : monthName(goal.month)}${fromLastYear ? ` ${year - 1}` : ""}, ${goal.area}`), choices);
  return item;
}

function showLists() {
  const leftOver = [...lastYear, ...goals.filter(isLeftOver)];
  byId("left-over").hidden = leftOver.length === 0;
  byId("left-over-list").replaceChildren(...leftOver.map(leftOverItem));

  byId("month-title").textContent = monthName(shownMonth);
  byId("previous").disabled = shownMonth === 1;
  byId("next").disabled = shownMonth === 12;
  fillList("month-list", goals.filter((g) => g.month === shownMonth),
    `Nothing for ${monthName(shownMonth)} yet. Two or three goals is plenty.`);

  byId("year-heading").textContent = `All of ${year}`;
  fillList("year-list", goals.filter((g) => g.month === null), "Your bigger goals for the year go here.");

  const done = goals.filter((g) => g.done).length;
  byId("summary").textContent = goals.length
    ? `${done} of ${goals.length} done in ${year}.`
    : "Start with one.";
}

function showMonth(month) {
  shownMonth = month;
  showForm();
  showLists();
}

async function load() {
  goals = await getJson(`/years/${year}/goals`, []);
  lastYear = await lastYearOpen();
  showLists();
}

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (pillarId === null) {
    message.textContent = "Pick an area first.";
    return;
  }
  const saved = await sendJson("POST", "/goals", {
    pillarId,
    month: forWholeYear ? null : shownMonth,
    title: title.value,
  });
  if (!saved) {
    message.textContent = "That didn’t save. Try again.";
    return;
  }
  title.value = "";
  title.focus();
  message.textContent = "Added.";
  load();
});

title.addEventListener("input", () => { message.textContent = ""; });
byId("previous").addEventListener("click", () => showMonth(shownMonth - 1));
byId("next").addEventListener("click", () => showMonth(shownMonth + 1));

async function start() {
  pillars = await getJson(`/years/${year}/pillars`, []);
  showForm();
  await load();
}

start();