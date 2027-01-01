// Lists you fill in: add, edit, move and remove. Used by most pages.

const entriesUrl = (kind) => `/years/${year}/entries/${kind}`;
const loadEntries = (kind) => getJson(entriesUrl(kind), []);
const addEntry = (kind, data) => sendJson("POST", entriesUrl(kind), data);
const saveEntry = (entry, changes) => sendJson("PUT", `/entries/${entry.id}`, { ...entry.data, ...changes });
const removeEntry = (entry) => sendJson("DELETE", `/entries/${entry.id}`);

function smallButton(text, label, onClick) {
  const button = element("button", text, "icon-button");
  button.type = "button";
  button.setAttribute("aria-label", label);
  button.title = label;
  button.addEventListener("click", onClick);
  return button;
}

// A labelled input for one field: { key, label, type, example, options }
function fieldInput(field, value) {
  const wrap = element("label", field.label);
  let input;
  if (field.type === "long") {
    input = element("textarea");
    input.rows = 3;
    input.maxLength = 10000;
  } else if (field.type === "choice") {
    input = element("select");
    input.add(new Option("-", ""));
    for (const option of field.options) { // "text" or ["value", "text"]
      const [value, text] = [option].flat();
      input.add(new Option(text ?? value, value));
    }
    // A choice that was renamed or removed since is kept, so editing something else doesn't clear it
    if (value != null && ![...input.options].some((o) => o.value === String(value))) {
      input.add(new Option(value, value));
    }
  } else {
    input = element("input");
    input.type = field.type ?? "text";
    if (input.type === "text") input.maxLength = 500;
    if (input.type === "number") { input.min = 0; input.step = "any"; }
  }
  if (field.example) input.placeholder = `e.g. ${field.example}`;
  input.name = field.key;
  if (field.type === "checkbox") input.checked = value === true;
  else input.value = value ?? "";
  wrap.append(input);
  return wrap;
}

function readForm(form, fields) {
  const data = {};
  for (const field of fields) {
    const input = form.elements[field.key];
    if (field.type === "checkbox") data[field.key] = input.checked;
    else if (input.value.trim() === "") data[field.key] = null;
    else data[field.key] = field.type === "number" || field.numeric ? Number(input.value) : input.value.trim();
  }
  return data;
}

/*
 * Builds a panel holding one list.
 *   kind, title, fields, hint
 *   line(data)   what to show for an entry: [main text, small text]
 *   tick         name of a true/false field to show as a tick box
 *   filter, sort, defaults, movable, limit, empty, onChange
 */
function listPanel(options) {
  const { kind, title, fields } = options;
  const panel = element("section", undefined, "panel");
  const list = element("ul");
  const note = element("p");
  note.setAttribute("role", "status");
  const add = element("div", undefined, "adder");
  const addWords = `Add ${options.one ?? "one"}`;
  // The field you can type straight into. Lists that need more than one line get a button instead.
  const quick = options.quick === false ? null
    : fields.find((f) => f.key === options.quick) ?? fields.find((f) => !f.type || f.type === "long");
  panel.append(element("h2", title));
  if (options.hint) panel.append(element("p", options.hint, "hint"));
  panel.append(list, add, note);

  let entries = [];

  const after = async (saved) => {
    note.textContent = saved ? "" : "That didn’t save. Try again.";
    if (saved) await refresh();
    if (saved) options.onChange?.();
  };

  function form(values, buttonText, onSubmit) {
    const f = element("form", undefined, "fields");
    f.append(...fields.map((field) => fieldInput(field, values[field.key])));
    f.append(element("button", buttonText, "text-button"));
    f.addEventListener("submit", (event) => {
      event.preventDefault();
      onSubmit(readForm(f, fields));
    });
    return f;
  }

  function item(entry, index, shown) {
    const li = element("li", undefined, "entry");
    const [main, small] = options.line(entry.data);
    const text = element("div", undefined, "entry-text");
    text.append(element("span", main || "(empty)"));
    if (small) text.append(element("small", small));
    if (options.meter) text.append(meter(...options.meter(entry.data)));

    if (options.tick) {
      const tick = element("button", undefined, "tick");
      tick.type = "button";
      tick.setAttribute("role", "checkbox");
      tick.setAttribute("aria-checked", entry.data[options.tick] === true);
      tick.append(element("i"), text);
      tick.addEventListener("click", async () =>
        after(await saveEntry(entry, { [options.tick]: !entry.data[options.tick] })));
      li.append(tick);
    } else {
      li.append(text);
    }

    const move = async (by) => {
      const ids = shown.map((e) => e.id);
      [ids[index], ids[index + by]] = [ids[index + by], ids[index]];
      after(await sendJson("PUT", `${entriesUrl(kind)}/order`, { ids }));
    };
    if (options.movable && index > 0) li.append(smallButton("↑", "Move up", () => move(-1)));
    if (options.movable && index < shown.length - 1) li.append(smallButton("↓", "Move down", () => move(1)));
    li.append(
      smallButton("✎", "Edit", () => {
        const editor = form({ ...entry.data }, "Save", async (data) =>
          after(await saveEntry(entry, data)));
        const cancel = element("button", "Cancel", "text-button");
        cancel.type = "button";
        cancel.addEventListener("click", draw);
        editor.append(cancel);
        li.replaceChildren(editor);
      }),
      smallButton("✕", "Remove", async () => {
        if (confirm("Remove this?")) after(await removeEntry(entry));
      }));
    return li;
  }

  function draw() {
    let shown = entries.filter((e) => options.filter?.(e.data) ?? true);
    if (options.sort) shown = [...shown].sort((a, b) => options.sort(a.data, b.data));
    list.replaceChildren(...shown.map((entry, i) => item(entry, i, shown)));
    const example = (quick ?? fields.find((f) => (!f.type || f.type === "long") && f.example))?.example;
    const hint = example ? `Nothing yet. For example: “${example}”.` : "Nothing yet. Add your first one.";
    if (shown.length === 0) list.append(element("li", options.empty ?? hint, "empty"));
    add.hidden = options.limit !== undefined && shown.length >= options.limit;
  }

  async function refresh() {
    entries = await loadEntries(kind);
    draw();
  }

  async function create(data) {
    const saved = await addEntry(kind, { ...options.hidden?.(), ...data });
    await after(saved);
    return saved;
  }

  // Every field, for when one line isn't enough
  const full = element("div");
  full.hidden = true;
  const toggle = element("button", quick ? "More details" : `+ ${addWords}`, "text-button");
  toggle.type = "button";
  let resetLine = () => {}; // goes back to the one line, in lists that have one

  function showFull(show, typed) {
    full.hidden = !show;
    toggle.setAttribute("aria-expanded", show);
    if (!show) return;
    const values = { ...options.defaults?.() };
    if (quick && typed) values[quick.key] = typed;
    const f = form(values, "Add", async (data) => {
      if (!await create(data)) return; // what was typed stays, to try again
      showFull(false);
      resetLine();
    });
    full.replaceChildren(f);
    f.querySelector("input, textarea, select").focus();
  }

  if (quick) {
    const line = element("form", undefined, "row");
    const input = element("input");
    input.maxLength = 500;
    input.placeholder = addWords;
    input.setAttribute("aria-label", addWords);
    input.enterKeyHint = "done";
    line.append(input, element("button", "Add", "text-button"));
    line.addEventListener("submit", async (event) => {
      event.preventDefault();
      const value = input.value.trim();
      if (value && await create({ ...options.defaults?.(), [quick.key]: value })) input.value = "";
    });
    toggle.addEventListener("click", () => {
      const open = full.hidden;
      line.hidden = open;
      toggle.textContent = open ? "Fewer details" : "More details";
      showFull(open, input.value.trim());
      if (!open) input.focus();
    });
    resetLine = () => {
      line.hidden = false;
      toggle.textContent = "More details";
      input.value = "";
    };
    toggle.className = "quiet-button";
    add.append(line, toggle, full);
  } else {
    toggle.addEventListener("click", () => showFull(full.hidden));
    add.append(toggle, full);
  }

  refresh();
  return { panel, refresh, draw };
}
