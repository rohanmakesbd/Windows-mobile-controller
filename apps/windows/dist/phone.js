// The full-screen view of the phone. Closing it also stops the sharing on the phone.
// The mouse and keyboard here control the phone, if the phone's owner allowed that.
const { invoke } = window.__TAURI__.core;
const picture = document.getElementById("picture");
const typing = document.getElementById("typing");

const send = (event) => invoke("phone_input", { event });
const key = (name) => send({ k: "key", key: name });

// Where the mouse is, as shares of the phone's screen. The picture is centred
// inside its box with black bars, which do not count.
function point(event) {
  const box = picture.getBoundingClientRect();
  const scale = Math.min(box.width / picture.naturalWidth, box.height / picture.naturalHeight);
  const width = picture.naturalWidth * scale;
  const height = picture.naturalHeight * scale;
  const x = (event.clientX - box.left - (box.width - width) / 2) / width;
  const y = (event.clientY - box.top - (box.height - height) / 2) / height;
  return { x, y, inside: x >= 0 && x <= 1 && y >= 0 && y <= 1 };
}

const clamp = (v) => Math.min(1, Math.max(0, v));

function gesture(from, to, ms) {
  send({ k: "gesture", x0: clamp(from.x), y0: clamp(from.y), x1: clamp(to.x), y1: clamp(to.y), ms });
}

let down = null;
picture.addEventListener("pointerdown", (event) => {
  if (event.button !== 0 || !picture.naturalWidth) return;
  const at = point(event);
  if (!at.inside) return;
  picture.setPointerCapture(event.pointerId);
  down = { at, time: event.timeStamp };
});
picture.addEventListener("pointerup", (event) => {
  if (event.button !== 0 || !down) return;
  // A short click is a tap, a held one a long press, a moved one a swipe.
  const ms = Math.round(Math.min(3000, Math.max(50, event.timeStamp - down.time)));
  gesture(down.at, point(event), ms);
  down = null;
});
picture.addEventListener("pointercancel", () => (down = null));

// The wheel scrolls by swiping the phone's screen.
let lastWheel = 0;
picture.addEventListener("wheel", (event) => {
  if (!picture.naturalWidth || event.timeStamp - lastWheel < 250) return;
  const at = point(event);
  if (!at.inside) return;
  lastWheel = event.timeStamp;
  gesture(at, { x: at.x, y: at.y - Math.sign(event.deltaY) * 0.3 }, 200);
});

document.addEventListener("contextmenu", (event) => {
  event.preventDefault();
  key("back");
});
for (const button of document.querySelectorAll("button[data-key]")) {
  button.addEventListener("click", () => key(button.dataset.key));
}

// A hidden box takes the typing, so Bangla keyboards and pasting work too.
function sendTyped() {
  if (typing.value) send({ k: "text", text: typing.value });
  typing.value = "";
}
typing.addEventListener("input", (event) => {
  if (!event.isComposing) sendTyped();
});
typing.addEventListener("compositionend", sendTyped);
typing.addEventListener("blur", () => setTimeout(() => typing.focus(), 0));
typing.focus();

document.addEventListener("keydown", (event) => {
  if (event.isComposing) return;
  if (event.key === "Escape") invoke("close_phone_view");
  else if (event.key === "Backspace" || event.key === "Enter") {
    event.preventDefault();
    key(event.key.toLowerCase());
  }
});

async function refresh() {
  try {
    const jpeg = await invoke("get_phone_screen");
    if (jpeg) picture.src = `data:image/jpeg;base64,${jpeg}`;
  } catch (_e) {
    // transient; the next tick will try again
  }
  setTimeout(refresh, 200);
}
refresh();
