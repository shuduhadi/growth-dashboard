// The year as a garden: every check-in is a flower, and flowers never disappear.
// They grow outwards from the middle in the order they came, so a missed day leaves no gap.

const MILESTONES = [7, 30, 50, 100, 150, 200, 250, 300, 365];

let flowers = null; // how many there are, once loaded

function svg(tag, attributes) {
  const el = document.createElementNS("http://www.w3.org/2000/svg", tag);
  for (const [name, value] of Object.entries(attributes)) el.setAttribute(name, value);
  return el;
}

// Where flower number i grows, in the spiral of a sunflower
function spot(i, total) {
  const distance = 94 * Math.sqrt((i + 0.5) / total);
  const angle = i * 2.39996;
  return [distance * Math.cos(angle), distance * Math.sin(angle)];
}

function flower(x, y) {
  const group = svg("g", { transform: `translate(${x.toFixed(1)} ${y.toFixed(1)})` });
  const bloom = svg("g", { class: "bloom" });
  for (let i = 0; i < 5; i++) {
    bloom.append(svg("ellipse", { cy: -2.5, rx: 1.6, ry: 2.3, transform: `rotate(${i * 72})` }));
  }
  bloom.append(svg("circle", { r: 1.2, class: "middle" }));
  group.append(bloom);
  return group;
}

async function showGarden() {
  const days = await getJson(`/check-ins?from=${year}-01-01&to=${year}-12-31`, []);
  const total = new Date(year, 1, 29).getDate() === 29 ? 366 : 365;
  const isNew = flowers !== null && days.length > flowers;
  flowers = days.length;

  const text = flowers === 0
    ? "Your first check-in plants the first flower."
    : `${flowers} ${flowers === 1 ? "flower" : "flowers"} so far`;
  const picture = svg("svg", { viewBox: "-100 -100 200 200", role: "img", "aria-label": text });
  for (let i = 0; i < total; i++) {
    const [x, y] = spot(i, total);
    if (i >= flowers) {
      picture.append(svg("circle", { cx: x.toFixed(1), cy: y.toFixed(1), r: 1, class: "seed" }));
      continue;
    }
    const grown = flower(x, y);
    grown.classList.toggle("with", showsFaith() && days[i].devotional);
    grown.classList.toggle("new", isNew && i === flowers - 1);
    picture.append(grown);
  }
  byId("garden").replaceChildren(picture);
  byId("garden-title").textContent = isThisYear ? "My garden" : `My ${year} garden`;
  byId("garden-count").textContent = text;
  if (isThisYear) await showStreak();
}

async function showStreak() {
  const streak = await getJson(`/streak?today=${realToday}`, null);
  byId("streak").hidden = !streak || streak.best === 0;
  if (!streak) return;
  const days = (n) => `${n} ${n === 1 ? "day" : "days"}`;
  const startingAgain = streak.current === 0 || (streak.current === 1 && streak.best > 1);
  byId("streak-now").textContent = startingAgain ? "Welcome back" : `${streak.current}-day streak`;
  byId("streak-best").textContent = `Your best is ${days(streak.best)}.`;
  byId("streak-best").hidden = streak.best === streak.current;
}

// Redraws after a check-in. Returns the milestone it reached, if any.
async function growGarden() {
  const before = flowers ?? 0;
  await showGarden();
  const reached = MILESTONES.find((m) => before < m && flowers >= m);
  if (reached) dropPetals(60);
  return reached;
}
