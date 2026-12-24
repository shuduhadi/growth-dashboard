const DAYS = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"];

const shortDay = (iso) => toDate(iso).toLocaleDateString("en-ZA", { weekday: "short", day: "numeric", month: "short" });

let day = today;
let month = thisMonth;

// ---------- a focus for each weekday ----------

async function weekdayPanel() {
  const panel = element("section", undefined, "panel");
  const form = element("div", undefined, "fields");
  const note = element("p");
  note.setAttribute("role", "status");
  panel.append(element("h2", "Each week"), form, note);

  const saved = await loadEntries("weekday");
  DAYS.forEach((name, i) => {
    let entry = saved.find((e) => e.data.day === i);
    const input = fieldInput({ key: "focus", label: name, example: i < 5 ? "Study for an hour" : "Rest" },
      entry?.data.focus);
    input.querySelector("input").addEventListener("change", async (event) => {
      const data = { day: i, focus: event.target.value.trim() || null };
      let ok;
      if (entry) ok = await saveEntry(entry, data);
      else ok = await addEntry("weekday", data);
      note.textContent = ok ? "Saved." : "That didn’t save.";
      entry = (await loadEntries("weekday")).find((e) => e.data.day === i);
    });
    form.append(input);
  });
  return panel;
}

// ---------- the chosen day ----------

const dayPicker = element("input");
dayPicker.type = "date";
dayPicker.value = day;
dayPicker.min = `${year}-01-01`;
dayPicker.max = `${year}-12-31`;
dayPicker.setAttribute("aria-label", "Day");

const priorities = listPanel({
  kind: "priority", title: "This week’s priorities", one: "a priority", limit: 3, tick: "done", movable: true,
  hint: "Up to three.",
  fields: [{ key: "text", label: "Priority", example: "Finish the CV" }],
  filter: (p) => p.week === mondayOf(day),
  hidden: () => ({ week: mondayOf(day), done: false }),
  line: (p) => [p.text],
});

const tasks = listPanel({
  kind: "task", title: "Tasks for the day", one: "a task", tick: "done",
  fields: [{ key: "text", label: "Task", example: "Email the tutor" }],
  filter: (t) => t.date === day,
  hidden: () => ({ date: day, done: false }),
  line: (t) => [t.text],
});
tasks.panel.insertBefore(dayPicker, tasks.panel.children[1]);
dayPicker.addEventListener("change", () => {
  day = dayPicker.value || today;
  tasks.draw();
  priorities.draw();
});

// ---------- important dates and the month ----------

const events = listPanel({
  kind: "event", title: "Important dates", one: "a date", quick: false,
  fields: [{ key: "date", label: "Date", type: "date" }, { key: "title", label: "What", example: "Exam" }],
  sort: (a, b) => (a.date ?? "").localeCompare(b.date ?? ""),
  line: (e) => [e.title, e.date ? shortDay(e.date) : ""],
  onChange: () => showCalendar(),
});

const calendarPanel = element("section", undefined, "panel");

async function showCalendar() {
  const dates = await loadEntries("event");
  const head = element("div", undefined, "panel-head");
  const buttons = element("div", undefined, "month-buttons");
  const arrow = (text, label, to) => {
    const b = smallButton(text, label, () => { month = to; showCalendar(); });
    b.disabled = to < 1 || to > 12;
    return b;
  };
  buttons.append(arrow("←", "Previous month", month - 1), arrow("→", "Next month", month + 1));
  head.append(element("h2", `${monthName(month)} ${year}`), buttons);

  const grid = element("div", undefined, "calendar");
  grid.append(...["M", "T", "W", "T", "F", "S", "S"].map((d) => element("span", d)));
  const first = `${year}-${String(month).padStart(2, "0")}-01`;
  for (let i = 0; i < (toDate(first).getDay() + 6) % 7; i++) grid.append(element("span"));
  const days = new Date(Number(year), month, 0).getDate();
  for (let n = 1; n <= days; n++) {
    const date = addDays(first, n - 1);
    const here = dates.filter((e) => e.data.date === date);
    const button = element("button", n);
    button.type = "button";
    button.classList.toggle("marked", here.length > 0);
    button.classList.toggle("today", date === today);
    button.title = here.map((e) => e.data.title).join(", ");
    button.setAttribute("aria-label", `${shortDay(date)} ${button.title}`);
    button.addEventListener("click", () => {
      day = dayPicker.value = date;
      tasks.draw();
      priorities.draw();
      tasks.panel.scrollIntoView({ behavior: "smooth" });
    });
    grid.append(button);
  }
  calendarPanel.replaceChildren(head, grid, element("p", "Tap a day to plan it.", "hint"));
}

async function start() {
  byId("page").append(tasks.panel, priorities.panel, calendarPanel, events.panel, await weekdayPanel());
  showCalendar();
}

start();
