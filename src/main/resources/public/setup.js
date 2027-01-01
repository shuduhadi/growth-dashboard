const message = byId("message");
const areaMessage = byId("area-message");
const texts = { title: "title", principle: "principle-input", vision: "vision", mission: "mission", letter: "letter" };
let pillars = [];

const examples = [
  ["e.g. Foundations", "e.g. Sleep and study routine"],
  ["e.g. Building", "e.g. One finished project"],
  ["e.g. Courage", "e.g. Apply and ask"],
  ["e.g. Rest and review", "e.g. Plan next year"],
];

function quarterInput(label, id, example) {
  const wrap = element("label", label);
  const input = element("input");
  input.id = id;
  input.maxLength = 200;
  input.placeholder = example;
  wrap.append(input);
  return wrap;
}

byId("quarters").append(...examples.flatMap(([theme, focus], i) => [
  quarterInput(`Quarter ${i + 1} theme`, `theme-${i}`, theme),
  quarterInput(`Quarter ${i + 1} lead focus`, `focus-${i}`, focus),
]));

// An area's row: rename it, move it up or down, or remove it
function areaItem(pillar, index) {
  const item = element("li", undefined, "row");
  const name = element("input");
  name.value = pillar.area;
  name.maxLength = 40;
  name.setAttribute("aria-label", `Name of ${pillar.area}`);
  name.addEventListener("change", () =>
    change("PUT", `/areas/${pillar.id}`, { name: name.value }));

  const button = (text, label, disabled, onClick) => {
    const b = element("button", text, "icon-button");
    b.type = "button";
    b.disabled = disabled;
    b.setAttribute("aria-label", `${label} ${pillar.area}`);
    b.addEventListener("click", onClick);
    return b;
  };
  const move = (by) => {
    const ids = pillars.map((p) => p.id);
    [ids[index], ids[index + by]] = [ids[index + by], ids[index]];
    change("PUT", `/years/${year}/areas/order`, { ids });
  };

  item.append(name,
    button("↑", "Move up", index === 0, () => move(-1)),
    button("↓", "Move down", index === pillars.length - 1, () => move(1)),
    button("✕", "Remove", false, () => {
      if (confirm(`Remove ${pillar.area} from ${year}? Past entries are kept.`)) {
        change("DELETE", `/areas/${pillar.id}`);
      }
    }));
  return item;
}

async function change(method, url, body) {
  const saved = await sendJson(method, url, body);
  areaMessage.textContent = saved ? "Saved." : "That didn’t save. Is that name already used?";
  await showAreas();
  return saved;
}

async function showAreas() {
  pillars = await getJson(`/years/${year}/pillars`, []);
  byId("areas").replaceChildren(...pillars.map(areaItem));
}

byId("add-area").addEventListener("submit", async (event) => {
  event.preventDefault();
  if (await change("POST", `/years/${year}/areas`, { name: byId("area-name").value })) {
    byId("area-name").value = "";
  }
});

byId("words").addEventListener("submit", async (event) => {
  event.preventDefault();
  const body = {};
  for (const [field, id] of Object.entries(texts)) body[field] = byId(id).value.trim() || null;
  body.quarters = examples.map((_, i) => ({
    theme: byId(`theme-${i}`).value.trim() || null,
    focus: byId(`focus-${i}`).value.trim() || null,
  }));
  const saved = await sendJson("PUT", `/years/${year}`, body);
  message.textContent = saved ? "Saved." : "That didn’t save. Try again.";
  if (saved) {
    byId("year-title").textContent = body.title ?? "Bloom365";
    byId("principle").textContent = body.principle ?? "";
  }
});

byId("new-year").addEventListener("submit", async (event) => {
  event.preventDefault();
  const number = Number(byId("new-number").value);
  const from = byId("from").value;
  const saved = await sendJson("POST", "/years", {
    year: number,
    from: from ? Number(from) : null,
    words: byId("bring-words").checked,
    areas: byId("bring-areas").checked,
    goals: byId("bring-goals").checked,
    schedule: byId("bring-schedule").checked,
    habits: byId("bring-habits").checked,
    categories: byId("bring-categories").checked,
  });
  if (!saved) {
    byId("new-message").textContent = `That didn’t work. ${number} may already have a plan.`;
    return;
  }
  location.search = `year=${number}`;
});

byId("about").addEventListener("submit", async (event) => {
  event.preventDefault();
  const saved = await sendJson("PUT", "/profile",
    { name: byId("your-name").value, birthday: byId("birthday").value || null, faith: byId("faith").checked });
  if (saved) useFaith(byId("faith").checked);
  byId("about-message").textContent = saved ? "Saved." : "That didn’t save. Check the name and birthday.";
});

async function showProfile() {
  byId("birthday").max = realToday;
  const profile = await getJson("/profile", null);
  if (!profile) return;
  byId("your-name").value = profile.name;
  byId("birthday").value = profile.birthday ?? "";
  byId("faith").checked = profile.faith;
}

async function start() {
  showProfile();
  byId("download").href = `/years/${year}/export`;
  const years = await getJson("/years", []);
  const latest = years.at(-1);

  byId("new-number").value = latest ? latest + 1 : Number(year);
  byId("from").add(new Option("Nothing, start empty", ""));
  for (const y of years) byId("from").add(new Option(y, y, false, y === latest));
  byId("from").addEventListener("change", () => { byId("bring").hidden = !byId("from").value; });
  byId("bring").hidden = !byId("from").value;

  const plan = years.includes(Number(year)) ? await getJson(`/years/${year}`, null) : null;
  if (!plan) {
    byId("summary").textContent = latest
      ? `There is no ${year} plan. Pick another year in the menu, or start one below.`
      : "Start your first year below.";
    return;
  }
  byId("words-title").textContent = year;
  for (const [field, id] of Object.entries(texts)) byId(id).value = plan[field] ?? "";
  plan.quarters.forEach((quarter, i) => {
    byId(`theme-${i}`).value = quarter.theme ?? "";
    byId(`focus-${i}`).value = quarter.focus ?? "";
  });
  byId("words").hidden = false;
  byId("areas-panel").hidden = false;
  byId("copy-panel").hidden = false;
  byId("to-goals").href = `/goals.html?year=${year}`;
  await showAreas();
}

start();
