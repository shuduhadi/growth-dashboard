const byDate = (a, b) => (b.date ?? "").localeCompare(a.date ?? "");
const date = { key: "date", label: "Date", type: "date" };
const dated = () => ({ date: today });

const reading = listPanel({
  kind: "reading", title: "Reading plan", one: "a reading", tick: "done",
  fields: [
    { key: "quarter", label: "Quarter", type: "choice", numeric: true, options: ["1", "2", "3", "4"] },
    { key: "plan", label: "What to read", example: "The book of James" },
  ],
  sort: (a, b) => (a.quarter ?? 5) - (b.quarter ?? 5),
  line: (r) => [r.plan, r.quarter ? `Quarter ${r.quarter}` : ""],
});

const passages = listPanel({
  kind: "passage", title: "Passages studied", one: "a passage",
  fields: [date, { key: "reference", label: "Passage", example: "Psalm 23" },
    { key: "notes", label: "Notes", type: "long", example: "What stood out to me" }],
  defaults: dated, sort: byDate,
  line: (p) => [p.reference, [p.date, p.notes].filter(Boolean).join("\n")],
});

const prayerFields = [date, { key: "prayer", label: "Prayer", type: "long", example: "Wisdom for a decision" },
  { key: "answered", label: "Answered", type: "checkbox" },
  { key: "answer", label: "How it was answered", type: "long" }];
const prayerLine = (p) => [p.prayer, [p.date, p.answer].filter(Boolean).join("\n")];

const prayers = listPanel({
  kind: "prayer", title: "Prayers", one: "a prayer", tick: "answered", fields: prayerFields,
  defaults: dated, sort: byDate, filter: (p) => !p.answered, line: prayerLine,
  onChange: () => answered.refresh(),
});

const answered = listPanel({
  kind: "prayer", title: "Answered prayers", one: "an answered prayer", tick: "answered", fields: prayerFields,
  defaults: () => ({ date: today, answered: true }), sort: byDate, filter: (p) => p.answered === true,
  line: prayerLine, onChange: () => prayers.refresh(),
});

const church = listPanel({
  kind: "church", title: "Church and fellowship", one: "a note",
  fields: [date, { key: "notes", label: "Notes", type: "long", example: "What the talk was about" }],
  defaults: dated, sort: byDate,
  line: (c) => [c.notes, c.date],
});

byId("page").append(reading.panel, passages.panel, prayers.panel, answered.panel, church.panel);
