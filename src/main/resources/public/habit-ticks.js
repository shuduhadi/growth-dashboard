// This week's habits with one tap to tick. Used by Habits and Overview.

const inWeekOf = (date, day) => date >= mondayOf(day) && date <= addDays(mondayOf(day), 6);

const weekCount = (habit, day) => (habit.data.done ?? []).filter((d) => inWeekOf(d, day)).length;

// "4 of 5 this week". No streaks.
function habitProgress(habit, day) {
  const count = weekCount(habit, day);
  return habit.data.perWeek ? `${count} of ${habit.data.perWeek} this week` : `${count} this week`;
}

function habitTick(habit, day, onChange) {
  const done = habit.data.done ?? [];
  const ticked = done.includes(day);
  const item = element("li", undefined, "goal");
  const tick = element("button", undefined, "tick");
  tick.type = "button";
  tick.setAttribute("role", "checkbox");
  tick.setAttribute("aria-checked", ticked);
  tick.append(element("i"), element("span", habit.data.name || "(no name)"));
  tick.addEventListener("click", async () => {
    const next = ticked ? done.filter((d) => d !== day) : [...done, day];
    if (await saveEntry(habit, { done: next })) onChange();
  });
  const count = element("small", habitProgress(habit, day));
  item.append(tick, count);
  const target = habit.data.perWeek;
  if (target) {
    count.classList.toggle("met", weekCount(habit, day) >= target);
    item.classList.add("has-meter");
    item.append(meter(weekCount(habit, day), target));
  }
  return item;
}
