// The Overview panels filled in from the other pages

async function showPlan() {
  const [tasks, priorities, weekdays] = await Promise.all(
    ["task", "priority", "weekday"].map(loadEntries));
  const weekday = (toDate(today).getDay() + 6) % 7;
  byId("day-focus").textContent = weekdays.find((w) => w.data.day === weekday)?.data.focus ?? "";

  const todo = [
    ...tasks.filter((t) => t.data.date === today),
    ...priorities.filter((p) => p.data.week === mondayOf(today)),
  ];
  byId("plan").replaceChildren(...todo.map((entry) => {
    const item = element("li", undefined, "goal");
    const tick = element("button", undefined, "tick");
    tick.type = "button";
    tick.setAttribute("role", "checkbox");
    tick.setAttribute("aria-checked", entry.data.done === true);
    tick.append(element("i"), element("span", entry.data.text ?? ""));
    tick.addEventListener("click", async () => {
      if (await saveEntry(entry, { done: !entry.data.done })) showPlan();
    });
    item.append(tick, element("small", entry.data.week ? "This week" : "Today"));
    return item;
  }));
  if (todo.length === 0) byId("plan").append(element("li", "Nothing planned.", "empty"));
}

async function showHabits() {
  const habits = await loadEntries("habit");
  byId("habits").replaceChildren(...habits.map((habit) => habitTick(habit, today, showHabits)));
  if (habits.length === 0) byId("habits").append(element("li", "No habits yet.", "empty"));
}

async function showFocus() {
  const quarter = Math.ceil(thisMonth / 3);
  const plan = await getJson(`/years/${year}`, null);
  const before = thisMonth > 1 ? await getJson(`/reflections/${year}/${thisMonth - 1}`, null) : null;
  const lines = [
    plan?.quarters[quarter - 1].theme,
    plan?.quarters[quarter - 1].focus,
    before?.focus,
  ].filter(Boolean);
  byId("focus").replaceChildren(...lines.map((line) => element("li", line)));
  if (lines.length === 0) byId("focus").append(element("li", "Set a quarter focus in Year setup.", "empty"));
}

showPlan();
showHabits();
showFocus();
