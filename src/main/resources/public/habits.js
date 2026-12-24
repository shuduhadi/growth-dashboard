let day = today;

const dayPicker = element("input");
dayPicker.type = "date";
dayPicker.value = day;
dayPicker.min = `${year}-01-01`;
dayPicker.max = today;
dayPicker.setAttribute("aria-label", "Day");

const ticks = element("ul");
const todayPanel = element("section", undefined, "panel");
todayPanel.append(element("h2", "Tick a day"), dayPicker, ticks);

async function showTicks() {
  const habits = await loadEntries("habit");
  ticks.replaceChildren(...habits.map((habit) => habitTick(habit, day, () => { showTicks(); mine.refresh(); })));
  if (habits.length === 0) ticks.append(element("li", "Add your first habit.", "empty"));
}

const mine = listPanel({
  kind: "habit", title: "My habits", one: "a habit", movable: true,
  fields: [
    { key: "name", label: "Habit", example: "Read ten pages" },
    { key: "perWeek", label: "How many times a week", type: "number", example: "5" },
  ],
  line: (h) => [h.name, h.perWeek ? `${h.perWeek} times a week` : ""],
  onChange: showTicks,
});

// Editing a habit must keep its ticks: the form only sends the fields it shows
dayPicker.addEventListener("change", () => {
  day = dayPicker.value || today;
  showTicks();
});

byId("page").append(todayPanel, mine.panel);
showTicks();
