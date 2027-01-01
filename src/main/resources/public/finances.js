// R 800, or R 120,50 when there are cents
function rand(amount) {
  const cents = Number.isInteger(Number(amount ?? 0)) ? 0 : 2;
  return `R ${Number(amount ?? 0).toLocaleString("en-ZA", { minimumFractionDigits: cents, maximumFractionDigits: cents })}`;
}

const amount = (key, label, example) => ({ key, label, type: "number", example });

let month = thisMonth;

const summary = element("section", undefined, "panel");

async function showSummary() {
  const [categories, money] = await Promise.all([loadEntries("category"), loadEntries("money")]);
  const inMonth = money.filter((m) => m.data.month === month);
  const add = (list) => list.reduce((sum, m) => sum + (m.data.amount ?? 0), 0);
  const spent = (name) => add(inMonth.filter((m) => m.data.category === name));
  // Without a category that says so, there is no telling if it came in or went out
  const sorted = categories.filter((c) => c.data.type).map((c) => c.data.name);
  const unsorted = add(inMonth.filter((m) => !sorted.includes(m.data.category)));

  const picker = element("select");
  picker.setAttribute("aria-label", "Month");
  for (let m = 1; m <= 12; m++) picker.add(new Option(monthName(m), m, false, m === month));
  picker.addEventListener("change", () => {
    month = Number(picker.value);
    showSummary();
    entries.draw();
  });

  const table = element("table");
  const head = table.insertRow();
  head.append(...["", "Budget", "Actual", "Left"].map((t) => element("th", t)));
  const totals = { income: 0, expense: 0 };
  for (const type of ["income", "expense"]) {
    for (const { data } of categories.filter((c) => c.data.type === type)) {
      const actual = spent(data.name);
      totals[type] += actual;
      const row = table.insertRow();
      row.append(element("th", data.name), element("td", data.budget == null ? "-" : rand(data.budget)),
        element("td", rand(actual)),
        element("td", data.budget == null ? "-" : rand(data.budget - actual)));
    }
  }
  const box = element("div", undefined, "scores");
  box.append(categories.length ? table : element("p", "Add a category to see budget against actual.", "empty"));
  summary.replaceChildren(element("h2", "The month"), picker, box,
    element("p", `In ${rand(totals.income)} · Out ${rand(totals.expense)} · Left over ${rand(totals.income - totals.expense)}`, "hint"));
  if (unsorted) {
    summary.append(element("p", `${rand(unsorted)} isn’t counted yet. Give it a category that is income or expense.`, "hint"));
  }
}

let entries;

async function start() {
  let names = (await loadEntries("category")).map((c) => c.data.name).filter(Boolean);
  const categoryField = { key: "category", label: "Category", type: "choice", options: names };

  const categories = listPanel({
    kind: "category", title: "Categories", one: "a category", movable: true,
    fields: [{ key: "name", label: "Name", example: "Transport" },
      { key: "type", label: "Type", type: "choice", options: [["income", "Income"], ["expense", "Expense"]] },
      amount("budget", "Budget for a month", "800")],
    defaults: () => ({ type: "expense" }),
    line: (c) => [c.name, [c.type === "income" ? "Income" : "Expense", c.budget != null && rand(c.budget)]
      .filter(Boolean).join(" · ")],
    // The category list in the money form is built from these
    onChange: () => location.reload(),
  });

  entries = listPanel({
    kind: "money", title: "Money in and out", one: "an amount", quick: false,
    fields: [categoryField, amount("amount", "Amount in rand", "150"),
      { key: "note", label: "Note", example: "Taxi" }],
    hidden: () => ({ month }),
    filter: (m) => m.month === month,
    line: (m) => [`${m.category ?? "No category"} · ${rand(m.amount)}`, m.note],
    onChange: showSummary,
  });

  const savings = listPanel({
    kind: "saving", title: "Savings goals", one: "a savings goal", movable: true,
    fields: [{ key: "name", label: "Saving for", example: "Emergency fund" },
      amount("target", "Target", "5000"), amount("saved", "Saved so far", "500")],
    line: (s) => [s.name, `${rand(s.saved)} of ${rand(s.target)}`],
    meter: (s) => [s.saved ?? 0, s.target ?? 0],
  });

  const debts = listPanel({
    kind: "debt", title: "Debts", one: "a debt", movable: true,
    fields: [{ key: "name", label: "Owed to", example: "Study loan" }, amount("owed", "Amount owed", "10000"),
      amount("paid", "Paid so far", "1000"), amount("monthly", "Paying each month", "500")],
    meter: (d) => [d.paid ?? 0, d.owed ?? 0],
    line: (d) => [d.name, `${rand((d.owed ?? 0) - (d.paid ?? 0))} left · ${rand(d.monthly)} a month`],
  });

  byId("page").append(summary, entries.panel, categories.panel, savings.panel, debts.panel);
  showSummary();
}

start();
