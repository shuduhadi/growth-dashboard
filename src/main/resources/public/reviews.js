// Each question is one long field
const questions = (list) => list.map(([key, label]) => ({ key, label, type: "long" }));
const answers = (data, fields) => fields.filter((f) => f.type === "long" && data[f.key])
  .map((f) => `${f.label}: ${data[f.key]}`).join("\n");

function reviewPanel(kind, title, first, list, heading, extra) {
  const fields = [...first, ...questions(list)];
  return listPanel({ kind, title, one: "a review", quick: false, fields, line: (d) => [heading(d), answers(d, fields)], ...extra });
}

const panels = [
  reviewPanel("weekly", "Weekly", [{ key: "week", label: "Week starting", type: "date" }],
    [["accomplished", "Accomplished"], ["struggled", "Struggled with"], ["learned", "Learned"],
      ["matched", "Did it match my goals?"], ["improve", "Improve next week"]],
    (d) => (d.week ? `Week of ${d.week}` : "A week"),
    { defaults: () => ({ week: mondayOf(today) }), sort: (a, b) => (b.week ?? "").localeCompare(a.week ?? "") }),
  reviewPanel("quarterly", "Quarterly",
    [{ key: "quarter", label: "Quarter", type: "choice", numeric: true, options: ["1", "2", "3", "4"] }],
    [["keep", "Keep"], ["stop", "Stop"], ["start", "Start"], ["focus", "Next focus"]],
    (d) => (d.quarter ? `Quarter ${d.quarter}` : "A quarter"),
    { defaults: () => ({ quarter: Math.ceil(thisMonth / 3) }), sort: (a, b) => (a.quarter ?? 5) - (b.quarter ?? 5) }),
  reviewPanel("yearly", `The year ${year}`, [],
    [["proud", "What I am proud of"], ["hard", "What was hard"], ["learned", "What I learned"],
      ["next", "What I want next year"]],
    () => "Looking back", { limit: 1 }),
];

byId("page").append(...panels.map((p) => p.panel));
