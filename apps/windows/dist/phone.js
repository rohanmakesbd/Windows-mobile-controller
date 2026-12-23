// The full-screen view of the phone. Closing it also stops the sharing on the phone.
const { invoke } = window.__TAURI__.core;
const picture = document.getElementById("picture");

document.addEventListener("keydown", (event) => {
  if (event.key === "Escape") invoke("close_phone_view");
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
