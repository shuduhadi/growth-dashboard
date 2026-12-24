const byDate = (a, b) => (b.date ?? "").localeCompare(a.date ?? "");
const name = (example) => ({ key: "name", label: "Name", example });
const join = (...parts) => parts.filter(Boolean).join(" · ");

const panels = [
  listPanel({
    kind: "application", title: "Job applications", one: "an application",
    fields: [
      { key: "company", label: "Company", example: "Acme" },
      { key: "role", label: "Role", example: "Junior developer" },
      { key: "link", label: "Link", type: "url", example: "https://example.com/job" },
      { key: "date", label: "Date applied", type: "date" },
      { key: "status", label: "Status", type: "choice", options: ["To apply", "Applied", "Interview", "Offer", "Closed"] },
      { key: "followUp", label: "Follow up on", type: "date" },
    ],
    defaults: () => ({ date: today }), sort: byDate,
    line: (a) => [join(a.company, a.role),
      [join(a.status, a.date), a.followUp && `Follow up ${a.followUp}`, a.link].filter(Boolean).join("\n")],
  }),
  listPanel({
    kind: "skill", title: "Skills", one: "a skill", movable: true,
    fields: [name("Linux"), { key: "level", label: "Level", type: "choice", options: ["Learning", "Comfortable", "Strong"] }],
    line: (s) => [s.name, s.level],
  }),
  listPanel({
    kind: "certification", title: "Certifications", one: "a certification", movable: true,
    fields: [name("A cloud fundamentals exam"),
      { key: "status", label: "Status", type: "choice", options: ["Planned", "Studying", "Booked", "Passed"] },
      { key: "date", label: "Date", type: "date" }],
    line: (c) => [c.name, join(c.status, c.date)],
  }),
  listPanel({
    kind: "project", title: "Projects", one: "a project", movable: true,
    fields: [name("Recipe app"), { key: "link", label: "Link", type: "url" },
      { key: "notes", label: "Notes", type: "long", example: "What is next" }],
    line: (p) => [p.name, [p.notes, p.link].filter(Boolean).join("\n")],
  }),
  listPanel({
    kind: "interview", title: "Interview notes", one: "a note",
    fields: [{ key: "date", label: "Date", type: "date" }, { key: "company", label: "Company", example: "Acme" },
      { key: "notes", label: "Notes", type: "long", example: "Questions they asked" }],
    defaults: () => ({ date: today }), sort: byDate,
    line: (i) => [join(i.company, i.date), i.notes],
  }),
];

byId("page").append(...panels.map((p) => p.panel));
