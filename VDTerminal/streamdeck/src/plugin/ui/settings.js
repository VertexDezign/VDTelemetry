// What every settings page shares: the page's own <select>, if it has one, and below it VDTerminal's address, which is
// saved once for the whole plugin. data-de is the German for a text.
//
// A <select>'s id is the setting's name and its first option the default. Saving replaces the key's settings, so a
// display starts over at its first view.

const ADDRESS = `
  <label>
    <span data-de="VDTerminal-Adresse">VDTerminal address</span>
    <input id="address" placeholder="http://localhost:3001" spellcheck="false">
  </label>
  <p data-de="Gilt für alle Tasten. Leer lassen, wenn VDTerminal auf diesem PC läuft. Sonst die http://-Adresse von dessen Verbinden-Seite eintragen und Enter drücken.">Used by every key. Leave it empty when VDTerminal runs on this PC. Otherwise enter the http:// address from its Connect page and press Enter.</p>`;

// Called by the deck software once the page has loaded.
function connectElgatoStreamDeckSocket(port, uuid, registerEvent, info, actionInfo) {
  document.body.insertAdjacentHTML("beforeend", ADDRESS);
  if (JSON.parse(info).application.language === "de") {
    for (const element of document.querySelectorAll("[data-de]")) element.textContent = element.dataset.de;
  }

  const socket = new WebSocket("ws://127.0.0.1:" + port);
  const send = (event, payload) => socket.send(JSON.stringify({ event, context: uuid, payload }));

  const select = document.querySelector("select");
  if (select) {
    select.value = JSON.parse(actionInfo).payload.settings[select.id] ?? select.options[0].value;
    select.onchange = () => send("setSettings", { [select.id]: select.value });
  }

  const address = document.querySelector("#address");
  address.onchange = () => send("setGlobalSettings", { address: address.value.trim() });
  socket.onopen = () => {
    socket.send(JSON.stringify({ event: registerEvent, uuid }));
    send("getGlobalSettings");
  };
  socket.onmessage = (message) => {
    const { event, payload } = JSON.parse(message.data);
    if (event === "didReceiveGlobalSettings") address.value = payload.settings.address ?? "";
  };
}
