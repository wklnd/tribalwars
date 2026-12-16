import { useEffect, useState } from "react";

// The quick bar's entries ({name, screen, icon}); kept per browser, like the original's per-account list (empty by default).
// shortcut: stored in localStorage only, move to the server if it should follow the player to other devices.
const KEY = "twlan_quickbar";
const EVENT = "twlan-quickbar";

export const QUICKBAR_PRESETS = [
  ["Headquarters", "building:HEADQUARTERS", "main"],
  ["Barracks", "train", "barracks"],
  ["Stable", "building:STABLE", "stable"],
  ["Workshop", "building:WORKSHOP", "garage"],
  ["Academy", "building:ACADEMY", "snob"],
  ["Smithy", "building:SMITHY", "smith"],
  ["Rally point", "place", "place"],
  ["Farm Assistant", "place:farm", "place"],
  ["Market", "market", "market"],
  ["Statue", "building:STATUE", "statue"],
  ["Map", "map", null],
  ["Reports", "report", null],
  ["Mail", "mail", null],
  ["Overviews", "overview_villages", null],
];

export function loadQuickbar() {
  try {
    const v = JSON.parse(localStorage.getItem(KEY) || "[]");
    return Array.isArray(v) ? v : [];
  } catch {
    return [];
  }
}

export function saveQuickbar(items) {
  localStorage.setItem(KEY, JSON.stringify(items));
  window.dispatchEvent(new Event(EVENT));
}

export function useQuickbar() {
  const [items, setItems] = useState(loadQuickbar);
  useEffect(() => {
    const on = () => setItems(loadQuickbar());
    window.addEventListener(EVENT, on);
    return () => window.removeEventListener(EVENT, on);
  }, []);
  return items;
}
