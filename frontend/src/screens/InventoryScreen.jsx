import { useCallback, useEffect, useState } from "react";
import { api } from "../api";
import { hashOf } from "../lib/nav";

/* Profile > Inventory and Daily Bonus. The original TWLan only has the menu entry (screen=inventory), so the layout follows
   the live game (item grid with a detail panel; 9 daily chests) using game.css classes; item art is a placeholder for now. */

const MODES = [
  ["inventory", "Inventory"],
  ["daily", "Daily Bonus"],
];
const PLACEHOLDER = "/graphic/items/placeholder.png";
const SLOTS = 20;

// what to print over the placeholder so items can be told apart: "+10%" for packages, "Wood" etc. for boosts
function tag(item) {
  const pct = item.name.match(/\((\d+%)\)/)?.[1];
  return pct ? "+" + pct : item.code === "WELCOME" ? "+10%" : item.name.split(" ")[0];
}

function ItemIcon({ item, size = 92 }) {
  return (
    <span className="inv-icon" style={{ width: size, height: size }}>
      <img src={PLACEHOLDER} alt="" width={size} height={size} />
      <span className="inv-tag">{tag(item)}</span>
    </span>
  );
}

function ItemInfo({ item, amount }) {
  return (
    <>
      <tr>
        <td>
          <img src={PLACEHOLDER} alt="" width={60} height={60} style={{ float: "right" }} />
          <b>{item.name}</b>
          <br />
          Consumable
          <br />
          {item.category}
          {amount != null && (
            <>
              <br />
              Owned: {amount}
            </>
          )}
        </td>
      </tr>
      <tr>
        <td style={{ whiteSpace: "pre-line" }}>{item.text}</td>
      </tr>
    </>
  );
}

function Inventory({ onChanged }) {
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const [category, setCategory] = useState("");
  const [search, setSearch] = useState("");
  const [selected, setSelected] = useState(null);
  const [changes, setChanges] = useState(null);

  useEffect(() => {
    api.inventory().then(setData).catch((e) => setError(e.message));
  }, []);

  const select = (item) => {
    setSelected(item.code);
    if (item.fresh) api.inventorySeen(item.code).then((d) => { setData(d); onChanged(); }).catch(() => {});
  };
  const use = (code) =>
    api.inventoryUse(code).then((d) => { setData(d); setError(null); onChanged(); }).catch((e) => setError(e.message));
  const toggleChanges = (e) => {
    e.preventDefault();
    if (changes) setChanges(null);
    else api.inventoryChanges().then(setChanges).catch((err) => setError(err.message));
  };

  if (!data) return error ? <div className="error_box">{error}</div> : null;
  const shown = data.items.filter((i) => (!category || i.category === category) && i.name.toLowerCase().includes(search.toLowerCase()));
  const item = data.items.find((i) => i.code === selected);
  return (
    <>
      {error && <div className="error_box">{error}</div>}
      <table className="vis" style={{ marginBottom: 8 }}>
        <tbody>
          <tr>
            <td>
              <select value={category} onChange={(e) => setCategory(e.target.value)}>
                <option value="">All items</option>
                {data.categories.map((c) => (
                  <option key={c} value={c}>{c}</option>
                ))}
              </select>{" "}
              <input type="text" placeholder="Start typing to search..." value={search} onChange={(e) => setSearch(e.target.value)} />
            </td>
          </tr>
        </tbody>
      </table>
      <div className="inv-layout">
        <div>
          <div className="inv-grid">
            {Array.from({ length: Math.max(SLOTS, Math.ceil(shown.length / 5) * 5) }, (_, n) => {
              const i = shown[n];
              return (
                <div key={i?.code ?? "empty" + n} className={"inv-slot" + (i && i.code === selected ? " selected" : "")} onClick={i ? () => select(i) : undefined}>
                  {i && (
                    <>
                      <ItemIcon item={i} />
                      {i.fresh && <span className="inv-new">New</span>}
                      {i.amount > 1 && <span className="inv-amount">{i.amount}</span>}
                    </>
                  )}
                </div>
              );
            })}
          </div>
          <a href={hashOf("inventory")} onClick={toggleChanges}>
            <b>View recent changes</b>
          </a>
          {changes && (
            <table className="vis" style={{ marginTop: 4 }}>
              <tbody>
                <tr>
                  <th>Date</th>
                  <th>Item</th>
                  <th>Change</th>
                  <th>Reason</th>
                </tr>
                {changes.map((c, n) => (
                  <tr key={n}>
                    <td>{new Date(c.at).toLocaleString()}</td>
                    <td>{c.name}</td>
                    <td>{c.delta > 0 ? "+" + c.delta : c.delta}</td>
                    <td>{c.reason}</td>
                  </tr>
                ))}
                {changes.length === 0 && (
                  <tr>
                    <td colSpan={4}>No changes yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          )}
        </div>
        {item && (
          <table className="vis inv-detail">
            <tbody>
              <ItemInfo item={item} amount={item.amount} />
              <tr>
                <td>
                  <a href="#" className="btn" onClick={(e) => { e.preventDefault(); use(item.code); }}>
                    Use
                  </a>
                </td>
              </tr>
            </tbody>
          </table>
        )}
      </div>
    </>
  );
}

function DailyBonus({ onChanged }) {
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const [got, setGot] = useState(null);
  const load = useCallback(() => api.dailyBonus().then(setData).catch((e) => setError(e.message)), []);
  useEffect(() => { load(); }, [load]);

  const open = (day) =>
    api.openChest(day).then((item) => { setGot(item); setError(null); load(); onChanged(); }).catch((e) => setError(e.message));

  if (!data) return error ? <div className="error_box">{error}</div> : null;
  const [y, m, d] = data.resetsOn.split("-");
  return (
    <div style={{ textAlign: "center" }}>
      <h3>Daily Login Bonus</h3>
      <p>Rewards reset: on {d}.{m}.{y}</p>
      {error && <div className="error_box">{error}</div>}
      {got && (
        <div className="info_box">
          You received: <b>{got.name}</b>. It is waiting in your <a href={hashOf("inventory")}>inventory</a>.
        </div>
      )}
      <div className="daily-grid">
        {data.chests.map((c) => (
          <div key={c.day} className={"daily-chest" + (c.day === 9 ? " gold" : "") + (c.opened ? " opened" : "")}>
            <span className="daily-day">{c.day}</span>
            <img src={PLACEHOLDER} alt="" width={92} height={92} />
            {c.opened && <span className="daily-state">Opened</span>}
            {!c.opened && c.unlocked && (
              <a href="#" className="btn daily-open" onClick={(e) => { e.preventDefault(); open(c.day); }}>
                Open
              </a>
            )}
            <table className="vis daily-tip">
              <tbody>
                <ItemInfo item={{ ...c.item, name: (c.amount > 1 ? c.amount + "× " : "") + c.item.name }} />
              </tbody>
            </table>
          </div>
        ))}
      </div>
    </div>
  );
}

export function InventoryScreen({ mode, go, onChanged }) {
  const current = mode === "daily" ? "daily" : "inventory";
  return (
    <>
      <h2>Profile</h2>
      <table className="vis modemenu" style={{ marginBottom: 10 }}>
        <tbody>
          <tr>
            {MODES.map(([m, label]) => (
              <td key={m} className={m === current ? "selected" : undefined} style={{ minWidth: 80 }}>
                <a href={hashOf("inventory:" + m)} onClick={(e) => go(e, "inventory:" + m)}>
                  {label}
                </a>
              </td>
            ))}
          </tr>
        </tbody>
      </table>
      {current === "daily" ? <DailyBonus onChanged={onChanged} /> : <Inventory onChanged={onChanged} />}
    </>
  );
}
