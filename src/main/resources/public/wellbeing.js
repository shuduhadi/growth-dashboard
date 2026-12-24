const scale = (key, label) => ({ key, label, type: "choice", numeric: true, options: ["1", "2", "3", "4", "5"] });

const log = listPanel({
  kind: "wellbeing", title: "Days", one: "a day", quick: false,
  fields: [
    { key: "date", label: "Date", type: "date" },
    scale("mood", "Mood (1 low, 5 good)"),
    scale("energy", "Energy (1 low, 5 good)"),
    { key: "sleep", label: "Hours of sleep", type: "number", example: "7" },
    { key: "movement", label: "Movement", example: "A short walk" },
    { key: "triggered", label: "What triggered me", type: "long", example: "A rushed morning" },
    { key: "helped", label: "What helped me", type: "long", example: "Talking to a friend" },
  ],
  defaults: () => ({ date: today }),
  sort: (a, b) => (b.date ?? "").localeCompare(a.date ?? ""),
  line: (w) => [
    [w.date, w.mood && `Mood ${w.mood}`, w.energy && `Energy ${w.energy}`, w.sleep != null && `${w.sleep}h sleep`]
      .filter(Boolean).join(" · "),
    [w.movement, w.triggered && `Triggered: ${w.triggered}`, w.helped && `Helped: ${w.helped}`]
      .filter(Boolean).join("\n"),
  ],
});

byId("page").classList.add("single");
byId("page").append(log.panel);
