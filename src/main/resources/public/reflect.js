const fields = ["proud", "challenged", "learned", "focus"];
const message = byId("message");

let shownYear = Number(year);
let shownMonth = thisMonth;
let pillars = [];
let scores = {};     // pillar id -> 1 to 5, for the month on screen
let unsaved = false;

function markUnsaved() {
  unsaved = true;
  message.textContent = "";
}

function showRatings() {
  const rows = pillars.map((pillar) => {
    const row = element("div", undefined, "rating");
    const chips = element("div", undefined, "chips");
    chips.setAttribute("role", "group");
    chips.setAttribute("aria-label", pillar.area);
    for (let score = 1; score <= 5; score++) {
      const button = element("button", score);
      button.type = "button";
      button.setAttribute("aria-pressed", scores[pillar.id] === score);
      button.addEventListener("click", () => {
        scores[pillar.id] = score;
        markUnsaved();
        showRatings();
      });
      chips.append(button);
    }
    row.append(element("span", pillar.area), chips);
    return row;
  });
  byId("ratings").replaceChildren(...rows);
  if (pillars.length === 0) byId("ratings").textContent = `There is no ${shownYear} plan yet.`;
  byId("save").disabled = pillars.length === 0;
}

async function showScores() {
  const all = await getJson(`/years/${shownYear}/scores`, []);
  byId("scores-title").textContent = `Scores in ${shownYear}`;

  const months = [...new Set(all.map((s) => s.month))];
  if (months.length === 0) {
    byId("scores").textContent = "Your scores will line up here, month by month.";
    return;
  }

  const table = element("table");
  const head = table.insertRow();
  head.append(element("th"), ...months.map((m) => element("th", monthName(m).slice(0, 3))));
  for (const pillar of pillars) {
    const row = table.insertRow();
    row.append(element("th", pillar.area), ...months.map((m) =>
      element("td", all.find((s) => s.month === m && s.pillarId === pillar.id)?.score ?? "-")));
  }
  byId("scores").replaceChildren(table);
}

async function open(newYear, newMonth) {
  shownYear = newYear;
  shownMonth = newMonth;
  pillars = await getJson(`/years/${shownYear}/pillars`, []);
  const saved = await getJson(`/reflections/${shownYear}/${shownMonth}`, {});

  byId("month-title").textContent = `${monthName(shownMonth)} ${shownYear}`;
  scores = { ...saved.scores };
  for (const field of fields) byId(field).value = saved[field] ?? "";
  unsaved = false;
  message.textContent = "";
  showRatings();
  await showScores();
}

function step(by) {
  if (unsaved && !confirm("Leave without saving this month?")) return;
  const date = new Date(shownYear, shownMonth - 1 + by);
  open(date.getFullYear(), date.getMonth() + 1);
}

byId("previous").addEventListener("click", () => step(-1));
byId("next").addEventListener("click", () => step(1));
for (const field of fields) byId(field).addEventListener("input", markUnsaved);
addEventListener("beforeunload", (event) => { if (unsaved) event.preventDefault(); });

byId("form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const body = { scores };
  for (const field of fields) body[field] = byId(field).value.trim() || null;

  if (!(await sendJson("PUT", `/reflections/${shownYear}/${shownMonth}`, body))) {
    message.textContent = "That didn’t save. Try again.";
    return;
  }
  unsaved = false;
  message.textContent = "Saved.";
  showScores();
});

const copy = byId("copy");
const nextYear = Number(year) + 1;
copy.textContent = `Start ${nextYear} from this plan`;
copy.addEventListener("click", async () => {
  if (!confirm(`Create the ${nextYear} plan from ${year}?`)) return;
  const saved = await sendJson("POST", `/years/${year}/copy`, {});
  byId("copy-message").textContent = saved
    ? `${nextYear} is ready.`
    : `That didn’t work. ${nextYear} may already have a plan.`;
});

// In the first week of a month, you're usually looking back at the one before
async function start() {
  const day = Number(today.slice(8, 10));
  if (day <= 7) {
    const before = new Date(Number(year), thisMonth - 2);
    if ((await getJson(`/years/${before.getFullYear()}/pillars`, [])).length) {
      return open(before.getFullYear(), before.getMonth() + 1);
    }
  }
  return open(Number(year), thisMonth);
}

start();
