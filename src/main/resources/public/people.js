const linkMessage = byId("link-message");
let hasLink = false;

function showLink(code) {
  hasLink = Boolean(code);
  byId("link").textContent = hasLink ? `${location.origin}/join.html?code=${code}` : "";
  for (const id of ["link", "copy", "close-link"]) byId(id).hidden = !hasLink;
  byId("new-link").textContent = hasLink ? "Make a new one" : "Make a link";
  byId("link-hint").textContent = hasLink
    ? "Anyone with this link can join, so send it only to people you choose. A new link turns this one off."
    : "Nobody new can join until you make a link.";
}

const loadLink = async () => showLink((await getJson("/invite", {})).code);

byId("new-link").addEventListener("click", async () => {
  if (hasLink && !confirm("Make a new link? The old one stops working. People who already joined stay.")) return;
  const made = await sendJson("POST", "/invite");
  linkMessage.textContent = made ? "" : "That didn’t work. Try again.";
  await loadLink();
});

byId("close-link").addEventListener("click", async () => {
  const closed = await sendJson("DELETE", "/invite");
  linkMessage.textContent = closed ? "Turned off. People who already joined stay." : "That didn’t work. Try again.";
  await loadLink();
});

byId("copy").addEventListener("click", async () => {
  try {
    await navigator.clipboard.writeText(byId("link").textContent);
    linkMessage.textContent = "Copied.";
  } catch {
    linkMessage.textContent = "Select the link above and copy it.";
  }
});

function personItem(person) {
  const item = element("li");
  const who = element("span", person.email);
  const joined = toDate(person.joinedOn).toLocaleDateString("en-ZA", { day: "numeric", month: "long", year: "numeric" });
  who.append(element("small", `Joined ${joined}`));
  const remove = element("button", "Remove", "text-button");
  remove.type = "button";
  remove.setAttribute("aria-label", `Remove ${person.email}`);
  remove.addEventListener("click", async () => {
    if (!confirm(`Remove ${person.email}? Everything they filled in is deleted, and it can’t be undone.`)) return;
    const removed = await sendJson("DELETE", `/people/${person.id}`);
    byId("people-message").textContent = removed ? "Removed." : "That didn’t work. Try again.";
    loadPeople();
  });
  item.append(who, remove);
  return item;
}

async function loadPeople() {
  const { people, most } = await getJson("/people", { people: [], most: 0 });
  byId("count").textContent = people.length === 0
    ? "Nobody yet. Send someone your link."
    : `${people.length} of up to ${most} people.`;
  byId("people").replaceChildren(...people.map(personItem));
}

async function start() {
  if (!(await me).runsTheApp) {
    location.replace("/");
    return;
  }
  loadLink();
  loadPeople();
  const google = await getJson("/google/status", {});
  if (!google.enabled) linkMessage.textContent = "Set up Sign in with Google first. People join with it.";
}

start();
