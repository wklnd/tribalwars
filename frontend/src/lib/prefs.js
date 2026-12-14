// Account-wide game settings (settings:settings): read synchronously from localStorage, mirrored to the server
// (/api/account/prefs) so they follow the player to another browser; the server copy wins at login.
import { api } from "../api";
import { lsGet, lsSet } from "./overview";

// [localStorage key, label, default]
export const PREFS = [
  ["twlan_hotkeys", "Hotkeys (a/d switch village, v overview, m map)", true],
  ["twlan_ov_visual", "Graphical village overview", true],
  ["twlan_ov_labels", "Show building levels in the graphical overview", true],
];

export const getPref = (key) => lsGet(key, PREFS.find((p) => p[0] === key)?.[2]);

const snapshot = () => Object.fromEntries(PREFS.map(([k]) => [k, getPref(k)]));

export function setPref(key, value) {
  lsSet(key, value);
  return api.savePrefs(JSON.stringify(snapshot())).catch(() => {});
}

export async function syncPrefs() {
  try {
    const { prefs } = await api.prefs();
    if (!prefs) return void api.savePrefs(JSON.stringify(snapshot()));
    const saved = JSON.parse(prefs);
    for (const [k] of PREFS) if (k in saved) lsSet(k, saved[k]);
  } catch {
    /* offline or unreadable: keep the local settings */
  }
}
