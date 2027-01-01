let words = "";

const search = element("input");
search.type = "search";
search.placeholder = "e.g. grateful";
search.setAttribute("aria-label", "Search the journal");

async function start() {
  const pillars = await getJson(`/years/${year}/pillars`, []);
  const journal = listPanel({
    kind: "journal", title: "Entries", one: "an entry", quick: false,
    fields: [
      { key: "date", label: "Date", type: "date" },
      { key: "area", label: "Area", type: "choice", options: pillars.map((p) => p.area) },
      { key: "text", label: "Entry", type: "long", example: "Today I noticed..." },
    ],
    defaults: () => ({ date: today }),
    sort: (a, b) => (b.date ?? "").localeCompare(a.date ?? ""),
    filter: (e) => [e.date, e.area, e.text].join(" ").toLowerCase().includes(words),
    empty: "No entries to show.",
    line: (e) => [e.text, [e.date, e.area].filter(Boolean).join(", ")],
  });
  journal.panel.insertBefore(search, journal.panel.children[1]);
  search.addEventListener("input", () => {
    words = search.value.trim().toLowerCase();
    journal.draw();
  });
  byId("page").classList.add("single");
  byId("page").append(journal.panel);
}

start();
