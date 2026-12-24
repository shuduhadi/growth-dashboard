// Used by the change password and forgot password pages
const form = document.getElementById("password-form");
const message = document.getElementById("message");

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  const fields = new FormData(form);
  if (fields.get("password") !== document.getElementById("again").value) {
    message.textContent = "Those two don’t match.";
    return;
  }
  message.textContent = "";
  try {
    const response = await fetch(form.dataset.action, { method: "POST", body: new URLSearchParams(fields) });
    const answer = await response.json();
    if (!response.ok) {
      message.textContent = answer.message ?? "That didn’t save. Try again.";
      return;
    }
    document.getElementById("code").textContent = answer.recoveryCode;
    form.hidden = true;
    document.getElementById("done").hidden = false;
  } catch {
    message.textContent = "That didn’t save. Try again.";
  }
});
