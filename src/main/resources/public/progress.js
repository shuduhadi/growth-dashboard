const entriesOf = (y, kind) => getJson(`/years/${y}/entries/${kind}`, []);
const average = (numbers) => numbers.length
  ? (numbers.reduce((a, b) => a + b, 0) / numbers.length).toFixed(1) : "-";

function table(title, years, rows) {
  const panel = element("section", undefined, "panel");
  const t = element("table");
  t.insertRow().append(element("th"), ...years.map((y) => element("th", y)));
  for (const [label, values] of rows) {
    t.insertRow().append(element("th", label), ...values.map((v) => element("td", v)));
  }
  const box = element("div", undefined, "scores");
  box.append(rows.length ? t : element("p", "Nothing to compare yet.", "empty"));
  panel.append(element("h2", title), box);
  return panel;
}

async function yearData(y) {
  const [time, pillars, scores, goals, habits, savings] = await Promise.all([
    getJson(`/time?from=${y}-01-01&to=${y}-12-31`, []),
    getJson(`/years/${y}/pillars`, []),
    getJson(`/years/${y}/scores`, []),
    getJson(`/years/${y}/goals`, []),
    entriesOf(y, "habit"),
    entriesOf(y, "saving"),
  ]);
  const byArea = (values) => new Map(values);
  return {
    time: byArea(time.map((a) => [a.area, a.minutes])),
    scores: byArea(pillars.map((p) =>
      [p.area, average(scores.filter((s) => s.pillarId === p.id).map((s) => s.score))])),
    goals: `${goals.filter((g) => g.done).length} of ${goals.length}`,
    ticks: habits.reduce((sum, h) => sum + (h.data.done?.length ?? 0), 0),
    saved: savings.reduce((sum, s) => sum + (s.data.saved ?? 0), 0),
  };
}

async function start() {
  const years = await getJson("/years", []);
  const data = await Promise.all(years.map(yearData));
  const rows = (key, format) => [...new Set(data.flatMap((d) => [...d[key].keys()]))]
    .map((area) => [area, data.map((d) => format(d[key].get(area)))]);

  byId("page").classList.add("single");
  byId("page").append(
    table("Time by area", years, rows("time", (m) => (m ? `${Math.floor(m / 60)}h ${m % 60}m` : "-"))),
    table("Average scores", years, rows("scores", (s) => s ?? "-")),
    table("Goals, habits and savings", years, years.length ? [
      ["Goals done", data.map((d) => d.goals)],
      ["Habit ticks", data.map((d) => d.ticks)],
      ["Saved", data.map((d) => `R ${d.saved.toLocaleString("en-ZA")}`)],
    ] : []));
}

start();
