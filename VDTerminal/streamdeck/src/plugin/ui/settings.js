// The one <select> of a settings page: its id is the setting's name, its first option the default, and data-de the
// German for a text. Saving replaces the key's settings, so a display starts over at its first view.

// Called by the deck software once the page has loaded.
function connectElgatoStreamDeckSocket(port, uuid, registerEvent, info, actionInfo) {
  const select = document.querySelector("select");
  if (JSON.parse(info).application.language === "de") {
    for (const element of document.querySelectorAll("[data-de]")) element.textContent = element.dataset.de;
  }
  select.value = JSON.parse(actionInfo).payload.settings[select.id] ?? select.options[0].value;

  const socket = new WebSocket("ws://127.0.0.1:" + port);
  socket.onopen = () => socket.send(JSON.stringify({ event: registerEvent, uuid }));
  select.onchange = () =>
    socket.send(JSON.stringify({ event: "setSettings", context: uuid, payload: { [select.id]: select.value } }));
}
