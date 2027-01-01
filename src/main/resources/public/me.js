const reminderMessage = byId("reminder-message");

function showReminder({ topic, at }) {
  const on = Boolean(topic);
  if (on) byId("at").value = at;
  byId("topic").textContent = topic ?? "";
  byId("reminder-steps").hidden = !on;
  byId("reminder-off").hidden = !on;
  byId("reminder-save").textContent = on ? "Save time" : "Turn on";
}

byId("reminder").addEventListener("submit", async (event) => {
  event.preventDefault();
  const at = byId("at").value;
  const saved = await sendJson("PUT", "/reminder", { at });
  reminderMessage.textContent = saved ? `On, every day at ${at}.` : "That didn’t save. Try again.";
  if (saved) showReminder(await getJson("/reminder", {}));
});

byId("reminder-off").addEventListener("click", async () => {
  const off = await sendJson("DELETE", "/reminder");
  reminderMessage.textContent = off ? "Turned off." : "That didn’t save. Try again.";
  if (off) showReminder({});
});

byId("delete").addEventListener("submit", async (event) => {
  event.preventDefault();
  if (await sendJson("DELETE", "/me")) {
    localStorage.clear();
    location.href = "/login.html?gone";
  } else {
    byId("delete-message").textContent = "That didn’t work. Nothing was deleted.";
  }
});

async function start() {
  const person = await me;
  byId("summary").textContent = person.email ? `You sign in as ${person.email}` : "";
  byId("password-panel").hidden = !person.runsTheApp;
  byId("delete").hidden = person.runsTheApp;
  const reminder = await getJson("/reminder", {});
  showReminder(reminder);
  if (reminder.topic) reminderMessage.textContent = `On, every day at ${reminder.at}.`;
}

start();
