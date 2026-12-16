// screen=report — mirrors templates/twlan/controllers/game/report/{index,overview,view_attack}.php.
// Every tab filters the list; "Ordner" manages the player's folders. Titles, folders, public links and forwarded
// reports come from /api/reports/state (ReportMetaContext).
// Single reports: hash "report:all:<id>"  (original: mode=all&view=<id>).
import { createContext, useContext, useEffect, useState } from "react";
import { api } from "../api";
import { PLAYER_NAME } from "../lib/data";
import { buildingTypeName } from "../lib/buildings";
import {
  TYPE_TO_ID,
  UNIT_LIST,
  fmtOnTime,
  hashParts,
  navigateTo,
  setHashTarget,
  villageDisplayName,
} from "../lib/military";
import { useUnitPopup } from "./military/UnitPopup";
import { isBattle, reportLoot, scoutsOnly } from "../lib/farm";
import { setSimPreset, simForm } from "../lib/simPreset";
import { setCommandPreset } from "../lib/commandPreset";
import { reportBBCode } from "../lib/reportExport";
import { VillageContext } from "./VillageContext";
import { hashOf, newTabClick } from "../lib/nav";

export const REPORT_MODES = [
  ["all", "all"],
  ["attack", "attacks"],
  ["defense", "Defenses"],
  ["support", "support"],
  ["trade", "trade"],
  ["other", "other"],
  ["forwarded", "forwarded"],
  ["public", "public"],
  ["filter", "Filter"],
  ["groups", "Ordner"],
];

/* Deleting goes to the server (/api/reports/delete). Before that existed, deleted reports were only hidden in the
   browser (LS_DELETED, not per world): those still hide, and are deleted on the server once their world's list shows
   them. Which reports were read stays per browser. */
const LS_PAGE_SIZE = "twlan_reports_page_size";
const LS_DELETED = "twlan2.reports.deleted";
const LS_READ = "twlan2.reports.read";
const LS_HIDDEN_DOTS = "twlan2.reports.hiddenDots"; // dot colours unticked in the list's "Show:" filter
const loadSet = (key) => {
  try {
    return new Set(JSON.parse(window.localStorage.getItem(key) || "[]"));
  } catch {
    return new Set();
  }
};
const saveSet = (key, set) => {
  try {
    window.localStorage.setItem(key, JSON.stringify([...set]));
  } catch {
    /* storage unavailable */
  }
};

// the player who attacked (reports written before players were named are the viewer's own attacks)
const attackerName = (r) => r.attackerPlayer ?? PLAYER_NAME;

// tabs with their own list or page ("all" shows everything)
const FILTERING_MODES = ["attack", "defense", "support", "trade", "other", "forwarded", "public", "filter", "groups"];

// {meta: server report state, act: (fn) => runs an api call that returns the new state}; null on a public report
const ReportMetaContext = createContext(null);

// The original's quickedit: the label, a rename icon, and an input in its place while editing.
function ReportTitle({ r, label }) {
  const ctx = useContext(ReportMetaContext);
  const [editing, setEditing] = useState(null);
  if (editing != null) {
    const save = (e) => {
      e.preventDefault();
      ctx.act(() => api.renameReport(r.id, editing)).then(() => setEditing(null));
    };
    return (
      <span className="quickedit" data-id={r.id}>
        <span className="quickedit-edit">
          <input type="text" value={editing} maxLength={80} autoFocus onChange={(e) => setEditing(e.target.value)} onKeyDown={(e) => { if (e.key === "Enter") save(e); if (e.key === "Escape") setEditing(null); }} />{" "}
          <input type="button" className="btn" value="OK" onClick={save} />
        </span>
      </span>
    );
  }
  return (
    <span className="quickedit" data-id={r.id}>
      <span className="quickedit-content">
        {label}
        {ctx && <> <a className="rename-icon" href="#" title="rename" onClick={(e) => { e.preventDefault(); setEditing(r.title ?? ""); }} /></>}
      </span>
    </span>
  );
}

// Rows under "Time" in a report view: who forwarded it, and its public link.
function ReportMetaRows({ r }) {
  const ctx = useContext(ReportMetaContext);
  const from = ctx?.meta?.forwardedFrom?.[r.id];
  const token = ctx?.meta?.publicTokens?.[r.id];
  return (
    <>
      {from && (
        <tr>
          <td>Forwarded by</td>
          <td>{from}</td>
        </tr>
      )}
      {token && (
        <tr>
          <td>Public link</td>
          <td><input type="text" readOnly size={40} value={`${location.origin}${location.pathname}#report_public:${token}`} onFocus={(e) => e.target.select()} /></td>
        </tr>
      )}
    </>
  );
}
// Reports name both players since they were added; only older ones (no attacker name either) fall back to the
// village's current owner. Otherwise a missing defender means barbarians, even if the village changed hands since.
function defenderOf(r, to) {
  if (r.defenderPlayer) return r.defenderPlayer;
  return r.attackerPlayer == null && to?.ownerType === "PLAYER" ? to.ownerName : null;
}

function inMode(r, mode, meta) {
  switch (mode) {
    case "forwarded": return !!meta?.forwardedFrom?.[r.id];
    case "public": return !!meta?.publicTokens?.[r.id];
    case "attack": return isBattle(r) && !r.defenderView;
    case "defense": return isBattle(r) && !!r.defenderView;
    case "support": return r.kind === "SUPPORT";
    case "trade": return r.kind === "TRADE";
    case "other": return false; // nothing writes other reports (yet)
    default: return true;
  }
}

// "conquers" for the battle that took the village, as in the original (#121)
function battleVerb(r) {
  return r.conquered ? "conquers" : "attacks";
}

// support and trade reports: the "from" village is the attacker side, the "to" village the defender side
function reportSubject(r, fromName, toName) {
  switch (r.event) {
    case "SUPPORT_ARRIVED": return `${attackerName(r)} (${fromName}) supports ${toName}`;
    case "SUPPORT_SENT_BACK": return `${toName} sent the support from ${fromName} back`;
    case "SUPPORT_WITHDRAWN": return `${attackerName(r)} (${fromName}) withdrew the support from ${toName}`;
    case "TRADE_DELIVERED": return `${fromName} delivers resources to ${toName}`;
    default: return isBattle(r) ? `${attackerName(r)} (${fromName}) ${battleVerb(r)} ${toName}` : `${fromName} - ${toName}`;
  }
}

function reportIcon(r) {
  if (r.event === "SUPPORT_ARRIVED") return "/graphic/command/support.png";
  if (r.kind === "SUPPORT") return "/graphic/command/back.png";
  if (r.kind === "TRADE") return "/graphic/buildings/market.png";
  return "/graphic/command/attack.png";
}

// green: nothing lost, yellow: won with losses, red: lost - from the viewer's side (a defender report is the mirror image);
// blue: support and trade, nothing to win or lose
function dotColor(r) {
  if (!isBattle(r)) return "blue";
  const viewerWon = r.defenderView ? r.outcome !== "ATTACKER_WIN" : r.outcome === "ATTACKER_WIN";
  if (!viewerWon) return "red";
  const lost = Object.values((r.defenderView ? r.defenderLosses : r.attackerLosses) ?? {}).reduce((a, b) => a + b, 0);
  return lost > 0 ? "yellow" : "green";
}

function useVillages() {
  const [villages, setVillages] = useState([]);
  useEffect(() => {
    let alive = true;
    api.getVillages().then((v) => alive && setVillages(v)).catch(() => {});
    return () => {
      alive = false;
    };
  }, []);
  return villages;
}

// One side of a report, by the village id the backend stored - never by name: every barbarian village is an
// "Abandoned Camp". Coordinates are the ones at the time of the battle; older reports fall back to the live village.
function reportVillage(r, side, villages) {
  const att = side === "attacker";
  const id = att ? r.attackerVillageId : r.defenderVillageId;
  const name = att ? r.attackerVillageName : r.defenderVillageName;
  const x = att ? r.attackerX : r.defenderX;
  const y = att ? r.attackerY : r.defenderY;
  const live = id != null ? villages.find((v) => v.id === id) : undefined;
  const at = x != null && y != null ? { x, y } : live;
  return { id: live?.id ?? id, live, label: at ? villageDisplayName({ name, x: at.x, y: at.y }) : name };
}

const toIdMap = (byType) => {
  const out = {};
  for (const u of UNIT_LIST) out[u.id] = 0;
  for (const [t, n] of Object.entries(byType ?? {})) if (TYPE_TO_ID[t]) out[TYPE_TO_ID[t]] = n;
  return out;
};

/* ---------------- list (overview.php) ---------------- */
const DOTS = [
  ["green", "no losses"],
  ["yellow", "won with losses"],
  ["red", "lost"],
  ["blue", "support, trade"],
];

// "Show:" row above the list: one checkbox per report dot colour
function DotFilter({ hidden, onToggle }) {
  return (
    <table className="vis" style={{ marginBottom: 4 }}>
      <tbody>
        <tr>
          <td>Show:</td>
          {DOTS.map(([color, label]) => (
            <td key={color} className="nowrap">
              <label>
                <input type="checkbox" checked={!hidden.has(color)} onChange={() => onToggle(color)} />
                <img src={`/graphic/dots/${color}.png`} alt="" /> {label}
              </label>
            </td>
          ))}
        </tr>
      </tbody>
    </table>
  );
}

function ReportList({ reports: everything, mode, villages, go, readIds, onDelete }) {
  const { meta, act } = useContext(ReportMetaContext);
  const folders = meta?.folders ?? [];
  const [folder, setFolder] = useState(null);
  const [search, setSearch] = useState("");
  const [forwardTo, setForwardTo] = useState(null);
  const [moveTo, setMoveTo] = useState("");
  const subjectOf = (r) => r.title ?? reportSubject(r, reportVillage(r, "attacker", villages).label, reportVillage(r, "defender", villages).label);
  const q = search.trim().toLowerCase();
  const all = everything
    .filter((r) => folder == null || meta?.folderOf?.[r.id] === folder)
    .filter((r) => mode !== "filter" || !q || [subjectOf(r), r.attackerPlayer, r.defenderPlayer].some((x) => (x ?? "").toLowerCase().includes(q)));
  const [hidden, setHidden] = useState(() => loadSet(LS_HIDDEN_DOTS));
  const toggleDot = (color) => {
    const next = new Set(hidden);
    if (next.has(color)) next.delete(color);
    else next.add(color);
    setHidden(next);
    saveSet(LS_HIDDEN_DOTS, next);
  };
  const matching = all.filter((r) => !hidden.has(dotColor(r)));
  const [sel, setSel] = useState({});
  const [pageSize, setPageSize] = useState(() => localStorage.getItem(LS_PAGE_SIZE) ?? "12");
  const [page, setPage] = useState(0);
  const size = Math.max(1, Math.min(1000, parseInt(localStorage.getItem(LS_PAGE_SIZE) ?? "12", 10) || 12));
  const pages = Math.max(1, Math.ceil(matching.length / size));
  const shownPage = Math.min(page, pages - 1);
  const reports = matching.slice(shownPage * size, (shownPage + 1) * size);
  const allSelected = reports.length > 0 && reports.every((r) => sel[r.id]);
  const picked = () => reports.filter((r) => sel[r.id]).map((r) => r.id);
  return (
    <>
      <table className="vis" width="100%">
        <tbody>
          <tr>
            <td align="center">
              {folder == null ? <strong>&gt;All&lt;</strong> : <a href="#" onClick={(e) => { e.preventDefault(); setFolder(null); setPage(0); }}>[All]</a>}{" "}
              {folders.map((f) => (
                <span key={f.id}>
                  {folder === f.id ? <strong>&gt;{f.name}&lt;</strong> : <a href="#" onClick={(e) => { e.preventDefault(); setFolder(f.id); setPage(0); }}>[{f.name}]</a>}{" "}
                </span>
              ))}
            </td>
            <td width="140">
              <a href={hashOf("report:groups")} onClick={(e) => go(e, "report:groups")}>» Create folder</a>
            </td>
          </tr>
        </tbody>
      </table>
      {mode === "filter" && (
        <table className="vis" style={{ marginBottom: 4 }}>
          <tbody>
            <tr>
              <td>Subject or player:</td>
              <td><input type="text" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0); }} /></td>
            </tr>
          </tbody>
        </table>
      )}

      <DotFilter hidden={hidden} onToggle={toggleDot} />
      <form
        method="post"
        onSubmit={(e) => {
          e.preventDefault();
          const ids = reports.filter((r) => sel[r.id]).map((r) => r.id);
          if (ids.length) onDelete(ids);
          setSel({});
        }}
      >
        <table id="report_list" className="vis" width="100%">
          <tbody>
            <tr>
              <th colSpan="2">Subject</th>
              <th>Received</th>
            </tr>
            {reports.map((r) => {
              const fromName = reportVillage(r, "attacker", villages).label;
              const toName = reportVillage(r, "defender", villages).label;
              return (
                <tr key={r.id}>
                  <td>
                    <input
                      name={`id_${r.id}`}
                      type="checkbox"
                      checked={!!sel[r.id]}
                      onChange={(e) => setSel({ ...sel, [r.id]: e.target.checked })}
                    />
                  </td>
                  <td style={{ overflow: "hidden" }}>
                    <div className="nowrap float_right" style={{ marginTop: 2 }}>
                      <img src={reportIcon(r)} className="" />
                    </div>
                    <img src={`/graphic/dots/${dotColor(r)}.png`} className="" />{" "}
                    <ReportTitle
                      r={r}
                      label={
                        <>
                          <a href={hashOf(`report:${mode}:${r.id}`)} onClick={(e) => go(e, `report:${mode}:${r.id}`)}>
                            <span className="quickedit-label">{r.title ?? reportSubject(r, fromName, toName)}</span>
                          </a>
                          {!readIds.has(r.id) && "(new)"}
                        </>
                      }
                    />
                  </td>
                  <td className="nowrap">{fmtOnTime(r.occurredAt)}</td>
                </tr>
              );
            })}
            {all.length === 0 && (
              <tr>
                <td colSpan="3">No reports.</td>
              </tr>
            )}
            {matching.length === 0 && all.length > 0 && (
              <tr>
                <td colSpan="3">No reports match the filter. Tick a colour above to show its reports.</td>
              </tr>
            )}
            <tr>
              <th colSpan="2">
                <input
                  name="all"
                  type="checkbox"
                  className="selectAll"
                  id="select_all"
                  checked={allSelected}
                  onChange={(e) => setSel(Object.fromEntries(reports.map((r) => [r.id, e.target.checked])))}
                />{" "}
                <label htmlFor="select_all">select all</label>
              </th>
              <th />
            </tr>
          </tbody>
        </table>

        {pages > 1 && (
          <table className="vis" width="100%">
            <tbody>
              <tr>
                <td align="center">
                  {Array.from({ length: pages }, (_, i) =>
                    i === shownPage ? (
                      <strong key={i}> &gt;{i + 1}&lt; </strong>
                    ) : (
                      <a key={i} className="paged-nav-item" href="#" onClick={(e) => { e.preventDefault(); setPage(i); setSel({}); }}>
                        {" "}[{i + 1}]{" "}
                      </a>
                    ),
                  )}
                </td>
              </tr>
            </tbody>
          </table>
        )}
        <table className="vis" align="left" style={{ float: "left" }}>
          <tbody>
            <tr>
              <td>
                <input type="hidden" value="0" name="from" readOnly />
                <input type="hidden" value={String(reports.length)} name="num_reports" readOnly />
                <input type="hidden" value="0" name="current_group_id" readOnly />
                <input className="btn btn-cancel" type="submit" value="Delete" name="del" />{" "}
                <input className="btn" type="button" value={mode === "public" ? "Unpublish" : "Publish"} name="forward"
                  onClick={() => { const ids = picked(); if (ids.length) act(() => api.publishReports(ids, mode !== "public")).then(() => setSel({})); }} />{" "}
                <input className="btn" type="button" value="Forward" name="real_forward" onClick={() => setForwardTo(forwardTo == null ? "" : null)} />
                {forwardTo != null && (
                  <>
                    {" "}to <input type="text" size={14} value={forwardTo} placeholder="player" onChange={(e) => setForwardTo(e.target.value)} />{" "}
                    <input className="btn" type="button" value="OK" onClick={() => {
                      const ids = picked();
                      if (ids.length && forwardTo.trim()) act(() => api.forwardReports(ids, forwardTo.trim()).then(() => api.reportState()), `Forwarded to ${forwardTo.trim()}.`).then((ok) => { if (ok) { setSel({}); setForwardTo(null); } });
                    }} />
                  </>
                )}
              </td>
              <td>
                <select name="group_id" value={moveTo} onChange={(e) => setMoveTo(e.target.value)}>
                  <option value="">No folder</option>
                  {folders.map((f) => <option key={f.id} value={f.id}>{f.name}</option>)}
                </select>{" "}
                <input className="btn" type="button" value="Move" name="arch"
                  onClick={() => { const ids = picked(); if (ids.length) act(() => api.moveReports(ids, moveTo === "" ? null : Number(moveTo))).then(() => setSel({})); }} />
              </td>
            </tr>
          </tbody>
        </table>
      </form>

      <form
        method="post"
        onSubmit={(e) => {
          e.preventDefault();
          const n = parseInt(pageSize, 10);
          if (n >= 1 && n <= 1000) {
            localStorage.setItem(LS_PAGE_SIZE, String(n));
            setPage(0);
          }
        }}
      >
        <table className="vis nowrap" align="left" style={{ float: "left" }}>
          <tbody>
            <tr>
              <th colSpan="2">Reports per page:</th>
              <td>
                <input name="page_size" type="text" style={{ width: 50 }} value={pageSize} onChange={(e) => setPageSize(e.target.value)} />
              </td>
              <td>
                <input className="btn" type="submit" value="Ok" />
              </td>
            </tr>
          </tbody>
        </table>
      </form>

      <div style={{ clear: "both" }}> </div>
    </>
  );
}

/* ---------------- single report (view_attack.php) ---------------- */
function UnitRows({ id, before, after, popup }) {
  return (
    <table id={id} className="vis" style={{ borderCollapse: "collapse" }}>
      <tbody>
        <tr className="center">
          <td />
          {UNIT_LIST.map((u) => (
            <td width="35" key={u.id}>
              <a className="unit_link" href="#" onClick={(e) => popup.open(e, u.id)}>
                <img src={`/graphic/unit/unit_${u.id}.png`} title={u.name} alt="" className={!before[u.id] ? "faded" : undefined} />
              </a>
            </td>
          ))}
        </tr>
        <tr>
          <td width="20%">Amount:</td>
          {UNIT_LIST.map((u) => (
            <td style={{ textAlign: "center" }} className={"unit-item" + (before[u.id] === 0 ? " hidden" : "")} key={u.id}>
              {before[u.id]}
            </td>
          ))}
        </tr>
        <tr>
          <td align="left" width="20%">losses:</td>
          {UNIT_LIST.map((u) => {
            const lost = before[u.id] - after[u.id];
            return (
              <td style={{ textAlign: "center" }} className={"unit-item" + (lost === 0 ? " hidden" : "")} key={u.id}>
                {lost}
              </td>
            );
          })}
        </tr>
      </tbody>
    </table>
  );
}

/* What the surviving scouts saw: resources, buildings, troops at home and troops away (depending on how many made it). */
function SpyInfo({ spy, popup }) {
  const units = (byType) => toIdMap(byType);
  const troopRow = (title, id, byType) => {
    const counts = units(byType);
    return (
      <tr>
        <th colSpan="2">{title}</th>
        <td colSpan="1" style={{ padding: 0 }}>
          <table id={id} className="vis" style={{ borderCollapse: "collapse" }}>
            <tbody>
              <tr className="center">
                {UNIT_LIST.map((u) => (
                  <td width="35" key={u.id}>
                    <a className="unit_link" href="#" onClick={(e) => popup.open(e, u.id)}>
                      <img src={`/graphic/unit/unit_${u.id}.png`} title={u.name} alt="" className={!counts[u.id] ? "faded" : undefined} />
                    </a>
                  </td>
                ))}
              </tr>
              <tr>
                {UNIT_LIST.map((u) => (
                  <td style={{ textAlign: "center" }} className={"unit-item" + (counts[u.id] ? "" : " hidden")} key={u.id}>
                    {counts[u.id]}
                  </td>
                ))}
              </tr>
            </tbody>
          </table>
        </td>
      </tr>
    );
  };
  return (
    <>
      <br />
      <table id="attack_spy" width="100%" style={{ border: "1px solid #DED3B9" }}>
        <tbody>
          <tr>
            <th colSpan="3">Espionage</th>
          </tr>
          <tr>
            <th>Resources:</th>
            <td colSpan="2">
              {[["wood", spy.wood], ["stone", spy.clay], ["iron", spy.iron]].map(([k, n]) => (
                <span className="nowrap" key={k}>
                  <span className={`icon header ${k}`}> </span>
                  {n}{" "}
                </span>
              ))}
            </td>
          </tr>
          {spy.level >= 2 && (
            <tr>
              <th>Buildings:</th>
              <td colSpan="2">
                {Object.entries(spy.buildings ?? {}).map(([type, level]) => (
                  <div key={type}>{`${buildingTypeName(type)} (Level ${level})`}</div>
                ))}
              </td>
            </tr>
          )}
          {spy.level >= 3 && troopRow("Troops in the village:", "spy_units_home", spy.unitsHome ?? {})}
          {spy.level >= 4 && troopRow("Troops outside:", "spy_units_away", spy.unitsAway ?? {})}
        </tbody>
      </table>
    </>
  );
}

// Newer / older report of the list the report was opened from (the current tab), newest first like the list
function ReportStep({ r, reports, mode, go, dir }) {
  const idx = reports.findIndex((x) => x.id === r.id);
  const to = idx < 0 ? null : reports[idx + dir];
  const newer = dir < 0;
  const label = newer ? "Newer report" : "Older report";
  const img = <img src={`/graphic/arrow_${newer ? "left" : "right"}.png`} style={{ verticalAlign: -2 }} alt="" />;
  if (!to) return <span className="grey" id={newer ? "report-prev" : "report-next"}>{newer ? <>{img} {label}</> : <>{label} {img}</>}</span>;
  return (
    <a href={hashOf(`report:${mode}:${to.id}`)} id={newer ? "report-prev" : "report-next"} onClick={(e) => go(e, `report:${mode}:${to.id}`)}>
      {newer ? <>{img} {label}</> : <>{label} {img}</>}
    </a>
  );
}

// "Delete" and newer / older report above a single report
function ReportActions({ r, reports, mode, go, onDelete }) {
  return (
    <table align="center" className="vis" width="100%" style={{ marginTop: -2 }}>
      <tbody>
        <tr>
          <td align="center" width="33%">
            <ReportStep r={r} reports={reports} mode={mode} go={go} dir={-1} />
          </td>
          <td align="center" width="34%">
            <a
              href="#"
              onClick={(e) => {
                onDelete([r.id]);
                go(e, "report:" + mode);
              }}
            >
              Delete
            </a>
          </td>
          <td align="center" width="33%">
            <ReportStep r={r} reports={reports} mode={mode} go={go} dir={1} />
          </td>
        </tr>
      </tbody>
    </table>
  );
}

function VillageCell({ side, go }) {
  return (
    <span className="village_anchor" data-id={side.id ?? ""}>
      <a href={hashOf(side.id ? "info_village:" + side.id : "info_village")} onClick={(e) => navigateTo(e, side.id ? "info_village:" + side.id : "info_village", go)}>{side.label}</a>
    </span>
  );
}

function PlayerCell({ name, go }) {
  return name ? <a href={hashOf("info_player:p_" + name)} onClick={(e) => navigateTo(e, "info_player:p_" + name, go)}>{name}</a> : "---";
}

function Resources({ wood, clay, iron }) {
  return (
    <>
      {[["wood", wood], ["stone", clay], ["iron", iron]].map(([k, n]) => (
        <span className="nowrap" key={k}>
          <span className={`icon header ${k}`}> </span>
          {Math.floor(n ?? 0)}{" "}
        </span>
      ))}
    </>
  );
}

// Support arriving / going home and merchants delivering: who, from where to where, and what
function OtherReportView({ report: r, reports, mode, villages, go, popup, onDelete }) {
  const from = reportVillage(r, "attacker", villages);
  const to = reportVillage(r, "defender", villages);
  const trade = r.kind === "TRADE";
  const units = toIdMap(r.attackerUnits);
  const back = r.tradeBack ?? {};
  const hasBack = (back.wood ?? 0) + (back.clay ?? 0) + (back.iron ?? 0) > 0;
  return (
    <table className="vis" width="470">
      <tbody>
        <tr>
          <td className="nopad">
            {onDelete && <ReportActions r={r} reports={reports} mode={mode} go={go} onDelete={onDelete} />}
            <table className="vis" width="100%">
              <tbody>
                <tr>
                  <th width="140">Subject</th>
                  <th>
                    <img src={`/graphic/dots/${dotColor(r)}.png`} alt="" />{" "}
                    <img src={reportIcon(r)} alt="" /> <ReportTitle r={r} label={r.title ?? reportSubject(r, from.label, to.label)} />
                  </th>
                </tr>
                <tr>
                  <td>Time</td>
                  <td>{fmtOnTime(r.occurredAt)}</td>
                </tr>
                <ReportMetaRows r={r} />
                <tr>
                  <td colSpan="2" valign="top" style={{ border: "solid 1px black", padding: 4 }}>
                    <table width="100%" style={{ border: "1px solid #DED3B9" }}>
                      <tbody>
                        <tr>
                          <th style={{ width: "20%" }}>{trade ? "Sender:" : "Supporter:"}</th>
                          <th><PlayerCell name={r.attackerPlayer} go={go} /></th>
                        </tr>
                        <tr>
                          <td>origin:</td>
                          <td><VillageCell side={from} go={go} /></td>
                        </tr>
                        <tr>
                          <th>{trade ? "Recipient:" : "Supported:"}</th>
                          <th><PlayerCell name={r.defenderPlayer} go={go} /></th>
                        </tr>
                        <tr>
                          <td>target:</td>
                          <td><VillageCell side={to} go={go} /></td>
                        </tr>
                      </tbody>
                    </table>
                    <br />
                    {trade ? (
                      <table width="100%" style={{ border: "1px solid #DED3B9" }}>
                        <tbody>
                          <tr>
                            <th style={{ width: "20%" }}>Delivered:</th>
                            <td><Resources wood={r.lootWood} clay={r.lootClay} iron={r.lootIron} /></td>
                          </tr>
                          {hasBack && (
                            <tr>
                              <th>Bringing back:</th>
                              <td><Resources wood={back.wood} clay={back.clay} iron={back.iron} /></td>
                            </tr>
                          )}
                        </tbody>
                      </table>
                    ) : (
                      <table className="vis" style={{ borderCollapse: "collapse" }}>
                        <tbody>
                          <tr className="center">
                            <td />
                            {UNIT_LIST.map((u) => (
                              <td width="35" key={u.id}>
                                <a className="unit_link" href="#" onClick={(e) => popup.open(e, u.id)}>
                                  <img src={`/graphic/unit/unit_${u.id}.png`} title={u.name} alt="" className={!units[u.id] ? "faded" : undefined} />
                                </a>
                              </td>
                            ))}
                          </tr>
                          <tr>
                            <td width="20%">Units:</td>
                            {UNIT_LIST.map((u) => (
                              <td style={{ textAlign: "center" }} className={"unit-item" + (units[u.id] === 0 ? " hidden" : "")} key={u.id}>
                                {units[u.id]}
                              </td>
                            ))}
                          </tr>
                        </tbody>
                      </table>
                    )}
                  </td>
                </tr>
              </tbody>
            </table>
          </td>
        </tr>
      </tbody>
    </table>
  );
}

function ReportView({ report: r, reports, mode, villages, go, popup, onDelete, onSelectVillage, currentVillageId }) {
  const from = reportVillage(r, "attacker", villages);
  const toSide = reportVillage(r, "defender", villages);
  const to = toSide.live;
  const fromName = from.label;
  const toName = toSide.label;
  const won = r.outcome === "ATTACKER_WIN";
  const lossesA = toIdMap(r.attackerLosses);
  const lossesD = toIdMap(r.defenderLosses);
  // the backend report only stores losses; use the sent/present troops when it provides them
  const beforeA = r.attackerUnits ? toIdMap(r.attackerUnits) : lossesA;
  const beforeD = r.defenderUnits ? toIdMap(r.defenderUnits) : lossesD;
  const afterA = Object.fromEntries(UNIT_LIST.map((u) => [u.id, Math.max(0, beforeA[u.id] - lossesA[u.id])]));
  const afterD = Object.fromEntries(UNIT_LIST.map((u) => [u.id, Math.max(0, beforeD[u.id] - lossesD[u.id])]));
  const showDefenderTroops = r.defenderView || won || Object.values(afterA).some((n) => n > 0);
  const luck = Number(r.luck ?? 0);
  const p = luck < 0 ? -2 * luck : 0;
  const g = luck > 0 ? 2 * luck : 0;
  const haul = reportLoot(r);
  const loot = { wood: haul.wood, stone: haul.clay, iron: haul.iron };
  const used = haul.total;
  const max = r.lootCapacity ?? used;
  const subject = r.title ?? `${attackerName(r)} (${fromName}) ${battleVerb(r)} ${toName}`;
  // the battle as it was fought (luck, morale, night bonus, wall), so the simulator gives the report's result;
  // the defenders only when the report shows them
  const toSim = (e, att, def, wall) => {
    setSimPreset(simForm({ att, def: showDefenderTroops ? def : {}, wall, morale: r.morale, luck, night: (r.nightBonus ?? 100) > 100 }));
    go(e, "place:sim");
  };
  // "attack again": from the village the attack came from (still ours?), at the other side's village
  const own = (side) => side.id != null && villages.some((v) => v.id === side.id && v.ownerType === "PLAYER" && v.ownerName === PLAYER_NAME);
  const enemy = r.defenderView ? from : toSide;
  const canRepeat = !r.defenderView && own(from);
  const attackFrom = (e, villageId, units) => {
    if (units) setCommandPreset(villageId, units);
    if (villageId != null && villageId !== currentVillageId) onSelectVillage?.(villageId);
    go(e, "place:" + enemy.id);
  };
  const [exporting, setExporting] = useState(false);
  const winner = won ? attackerName(r) : defenderOf(r, to) ?? "Defender";
  const exportCode = exporting
    ? reportBBCode(r, {
        subject, time: fmtOnTime(r.occurredAt), winner, luck, showDefenderTroops, ids: toIdMap,
        attacker: r.attackerPlayer ?? (from.live?.ownerType === "PLAYER" ? from.live.ownerName : null),
        defender: defenderOf(r, to),
        fromLabel: fromName, toLabel: toName, beforeA, lossesA, beforeD, lossesD,
        loot: won && !scoutsOnly(r) ? { ...haul, max } : null,
      })
    : "";

  return (
    <>
      <table className="vis" width="470">
        <tbody>
          <tr>
            <td className="nopad">
              {onDelete && (
              <table align="center" className="vis" width="100%" style={{ marginTop: -2 }}>
                <tbody>
                  <tr>
                    <td align="center" width="20%" style={{ display: "none" }}>
                      {/* TODO */}
                      <a href="#" onClick={(e) => e.preventDefault()}>Weiterleiten</a>
                    </td>
                    <td align="center" width="20%" style={{ display: "none" }}>
                      {/* TODO */}
                      <a href="#" onClick={(e) => e.preventDefault()}>Verschieben</a>
                    </td>
                    <td align="center" width="20%">
                      <ReportStep r={r} reports={reports} mode={mode} go={go} dir={-1} />
                    </td>
                    <td align="center" width="20%">
                      <a
                        href="#"
                        onClick={(e) => {
                          onDelete([r.id]);
                          go(e, "report:" + mode);
                        }}
                      >
                        Delete
                      </a>
                    </td>
                    <td align="center" width="20%">
                      <a
                        href="#"
                        id="report_export"
                        onClick={(e) => {
                          e.preventDefault();
                          setExporting((x) => !x);
                        }}
                      >
                        Export
                      </a>
                    </td>
                    <td align="center" width="20%">
                      <ReportStep r={r} reports={reports} mode={mode} go={go} dir={1} />
                    </td>
                  </tr>
                  <tr className="move_list" style={{ display: "none" }}>
                    {/* TODO */}
                    <td align="center" colSpan="4">
                      <form method="POST" onSubmit={(e) => e.preventDefault()}>
                        <select name="group_id">
                          <option value="127">Archiv</option>
                        </select>
                        <input className="btn" type="submit" value="Verschieben" />
                      </form>
                    </td>
                  </tr>
                </tbody>
              </table>
              )}

              <table className="vis">
                <tbody>
                  <tr>
                    <th width="140">Subject</th>
                    <th width="400">
                      <img src={`/graphic/dots/${dotColor(r)}.png`} className="" />{" "}
                      <ReportTitle r={r} label={<span className="quickedit-label">{subject}</span>} />
                    </th>
                  </tr>
                  <tr>
                    <td>Time</td>
                    <td>{fmtOnTime(r.occurredAt)}</td>
                  </tr>
                  <ReportMetaRows r={r} />
                  <tr>
                    <td colSpan="2" valign="top" height="160" style={{ border: "solid 1px black", padding: 4 }}>
                      <h3>{`${winner} has won`}</h3>
                      <div className="report_image image_attack_won">
                        <div className="report_transparent_overlay">
                          <h4>Attackerluck</h4>
                          <table id="attack_luck">
                            <tbody>
                              <tr>
                                <td className="nobg">
                                  <img src={`/graphic/rabe${luck < 0 ? "" : "_grau"}.png`} alt="bad luck" className="" />
                                </td>
                                <td className="nobg">
                                  <table className="luck" cellSpacing="0" cellPadding="0">
                                    <tbody>
                                      <tr>
                                        <td className="luck-item nobg" width="0" height="12" />
                                        <td className="luck-item nobg" width={50 - p} />
                                        {p !== 0 && (
                                          <td className="luck-item nobg" style={{ backgroundImage: "url(/graphic/balken_pech.png)" }} width={p} />
                                        )}
                                        <td className="luck-item nobg" width="1" style={{ backgroundColor: "black" }} />
                                        {g !== 0 && (
                                          <td className="luck-item nobg" style={{ backgroundImage: "url(/graphic/balken_glueck.png)" }} width={g} height="12" />
                                        )}
                                        <td className="luck-item nobg" width={50 - g} />
                                      </tr>
                                    </tbody>
                                  </table>
                                </td>
                                <td className="nobg">
                                  <img src={`/graphic/klee${luck > 0 ? "" : "_grau"}.png`} alt="luck" className="" />
                                </td>
                                <td className="nobg">
                                  <b>{`${luck}%`}</b>
                                </td>
                              </tr>
                            </tbody>
                          </table>
                          {r.morale != null && <h4>{`Morale: ${r.morale}%`}</h4>}
                          {r.nightBonus != null && r.nightBonus > 100 && (
                            <h4>{`Night bonus: defence x${r.nightBonus / 100}`}</h4>
                          )}
                        </div>
                      </div>

                      <table id="attack_info_att" width="100%" style={{ border: "1px solid #DED3B9" }}>
                        <tbody>
                          <tr>
                            <th style={{ width: "20%" }}>Attacker:</th>
                            <th>
                              <a href={hashOf(r.attackerPlayer ? "info_player:p_" + r.attackerPlayer : "info_player")} onClick={(e) => navigateTo(e, r.attackerPlayer ? "info_player:p_" + r.attackerPlayer : "info_player", go)}>{attackerName(r)}</a>
                            </th>
                          </tr>
                          <tr>
                            <td>origin:</td>
                            <td>
                              <span className="village_anchor contexted" data-player="2" data-id={from?.id ?? ""}>
                                <a href={hashOf(from?.id ? "info_village:" + from.id : "info_village")} onClick={(e) => navigateTo(e, from?.id ? "info_village:" + from.id : "info_village", go)}>{fromName}</a>{" "}
                                <VillageContext village={from.live} currentId={currentVillageId} go={go} />
                              </span>
                            </td>
                          </tr>
                          <tr>
                            <td colSpan="2" style={{ padding: 0 }}>
                              <UnitRows id="attack_info_att_units" before={beforeA} after={afterA} popup={popup} />
                            </td>
                          </tr>
                        </tbody>
                      </table>
                      <br />

                      <table id="attack_info_def" width="100%" style={{ border: "1px solid #DED3B9" }}>
                        <tbody>
                          <tr>
                            <th style={{ width: "20%" }}>Defender:</th>
                            <th>{defenderOf(r, to) ? <a href={hashOf("info_player:p_" + defenderOf(r, to))} onClick={(e) => navigateTo(e, "info_player:p_" + defenderOf(r, to), go)}>{defenderOf(r, to)}</a> : "---"}</th>
                          </tr>
                          <tr>
                            <td>target:</td>
                            <td>
                              <span className="village_anchor contexted" data-player="0" data-id={toSide.id ?? ""}>
                                <a href={hashOf(toSide.id ? "info_village:" + toSide.id : "info_village")} onClick={(e) => navigateTo(e, toSide.id ? "info_village:" + toSide.id : "info_village", go)}>{toName}</a>{" "}
                                <VillageContext village={toSide.live} currentId={currentVillageId} go={go} />
                              </span>
                            </td>
                          </tr>
                          {!showDefenderTroops ? (
                            <tr>
                              <td colSpan="2">
                                None of your troops have returned.
                                <br /> No information about the strength of your enemy's army could be collected
                              </td>
                            </tr>
                          ) : (
                            <tr>
                              <td colSpan="2" style={{ padding: 0 }}>
                                <UnitRows id="attack_info_def_units" before={beforeD} after={afterD} popup={popup} />
                              </td>
                            </tr>
                          )}
                        </tbody>
                      </table>
                      <br />
                      <table id="attack_results" width="100%" style={{ border: "1px solid #DED3B9" }}>
                        <tbody>
                          {won && !scoutsOnly(r) && (
                            <tr>
                              <th>Loot:</th>
                              <td width="250">
                                {["wood", "stone", "iron"].map((k) => (
                                  <span className="nowrap" key={k}>
                                    <span className={`icon header ${k}`}> </span>
                                    {loot[k]}
                                  </span>
                                ))}
                              </td>
                              <td>{`${used}/${max}`}</td>
                            </tr>
                          )}
                          {r.wallBefore != null && r.wallAfter != null && r.wallAfter < r.wallBefore && (
                            <tr>
                              <th>Wall:</th>
                              <td colSpan="2">
                                Wall damaged from level <b>{r.wallBefore}</b> to <b>{r.wallAfter}</b>
                              </td>
                            </tr>
                          )}
                          {Object.entries(r.buildingDamage ?? {})
                            .filter(([type]) => type !== "WALL")
                            .map(([type, levels]) => (
                              <tr key={type}>
                                <th>Damage:</th>
                                <td colSpan="2">
                                  <b>{buildingTypeName(type)}</b> was damaged by <b>{levels}</b> {levels === 1 ? "level" : "levels"}
                                </td>
                              </tr>
                            ))}
                          {r.loyaltyFrom != null && r.loyaltyTo != null && (
                            <tr>
                              <th>Loyalty:</th>
                              <td colSpan="2">
                                Loyalty loss from <b>{Math.ceil(r.loyaltyFrom)}</b> to <b>{Math.ceil(r.loyaltyTo)}</b>
                                {r.conquered && (
                                  <>
                                    <br />
                                    <b>The village has been conquered.</b>
                                  </>
                                )}
                              </td>
                            </tr>
                          )}
                        </tbody>
                      </table>
                      {r.spy && <SpyInfo spy={r.spy} popup={popup} />}
                      <br />
                      <a id="sim_insert_all" href="#" onClick={(e) => toSim(e, beforeA, beforeD, r.wallBefore)}>
                        » Insert troops into the simulator
                      </a>
                      <br />
                      <a id="sim_insert_survivors" href="#" onClick={(e) => toSim(e, afterA, afterD, r.wallAfter ?? r.wallBefore)}>
                        » Insert surviving troops into the simulator
                      </a>
                      <hr />
                      {enemy.live && !own(enemy) && (
                        <a id="report_attack" href="#" onClick={(e) => attackFrom(e, canRepeat ? from.id : null)}>
                          » Attack this village
                        </a>
                      )}
                      {canRepeat && enemy.live && (
                        <>
                          <br />
                          <a id="report_attack_same" href="#" onClick={(e) => attackFrom(e, from.id, beforeA)}>
                            » Attack again with the same troops
                          </a>
                          <br />
                          <a id="report_attack_all" href="#" onClick={(e) => attackFrom(e, from.id, "all")}>
                            » Attack again with all troops
                          </a>
                        </>
                      )}
                      <hr />
                      <a style={{ display: "none" }} href="#" onClick={(e) => e.preventDefault()}>
                        » Publish the report
                      </a>
                    </td>
                  </tr>
                </tbody>
              </table>
            </td>
          </tr>
        </tbody>
      </table>
      {exporting && (
        <table className="vis" width="470" id="report_export_box">
          <tbody>
            <tr>
              <th>Export as BB code</th>
            </tr>
            <tr>
              <td>
                <p style={{ margin: "2px 0 4px" }}>Copy this into a forum post, tribe mail or message to show the report there.</p>
                <textarea
                  cols="55"
                  rows="12"
                  style={{ width: "98%" }}
                  onClick={(e) => e.target.select()}
                  readOnly
                  id="report_export_code"
                  value={exportCode}
                />
              </td>
            </tr>
          </tbody>
        </table>
      )}
    </>
  );
}

export function ReportsScreen({ reports = [], mode = "all", go, onReportsChanged, onSelectVillage, currentVillageId }) {
  const villages = useVillages();
  const popup = useUnitPopup();
  const [deleted, setDeleted] = useState(() => loadSet(LS_DELETED));
  const [readIds, setReadIds] = useState(() => loadSet(LS_READ));
  const [meta, setMeta] = useState(null);
  const [notice, setNotice] = useState(null);
  const [, force] = useState(0);

  // "report:<mode>:<id>" -> single report view (original: &mode=all&view=<id>)
  const parts = hashParts();
  const viewId = parts[0] === "report" && parts[2] ? Number(parts[2]) : null;
  // "attacks" / "Defenses" split the battles by the side the viewer was on; "support" / "trade" by kind
  const visible = reports
    .filter((r) => !deleted.has(r.id) && inMode(r, mode, meta))
    .map((r) => (meta?.titles?.[r.id] ? { ...r, title: meta.titles[r.id] } : r));
  const viewed = viewId != null ? visible.find((r) => r.id === viewId) : null;

  // opened reports are kept on the server; marks from before that (this browser only) are uploaded once
  useEffect(() => {
    let live = true;
    api
      .reportState()
      .then((st) => {
        if (!live) return;
        setMeta(st);
        const server = new Set(st.read ?? []);
        const local = [...loadSet(LS_READ)].filter((id) => !server.has(id) && reports.some((r) => r.id === id));
        if (local.length) api.markReportsRead(local.slice(0, 1000)).catch(() => {});
        setReadIds((cur) => new Set([...cur, ...server]));
      })
      .catch(() => {});
    return () => {
      live = false;
    };
    // once per visit of the reports screen
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  useEffect(() => {
    if (viewed && !readIds.has(viewed.id)) {
      const next = new Set(readIds).add(viewed.id);
      setReadIds(next);
      saveSet(LS_READ, next);
      api.markReportsRead([viewed.id]).catch(() => {});
    }
  }, [viewed, readIds]);

  const [deleteError, setDeleteError] = useState(null);
  // runs a call that answers with the new report state; false when the server refused
  const act = async (fn, done = null) => {
    setDeleteError(null);
    setNotice(null);
    try {
      setMeta(await fn());
      if (done) setNotice(done);
      return true;
    } catch (err) {
      setDeleteError(err?.message ?? "That did not work.");
      return false;
    }
  };
  // hidden at once, deleted on the server, then the list is fetched again; shown again if the server refused
  const onDelete = (ids) => {
    setDeleteError(null);
    setDeleted((d) => new Set([...d, ...ids]));
    api.deleteReports(ids)
      .then(() => onReportsChanged?.())
      .catch((err) => {
        setDeleted((d) => new Set([...d].filter((i) => !ids.includes(i))));
        setDeleteError(err?.message ?? "The reports could not be deleted.");
      });
  };
  // reports only hidden by an older version of this page: delete the ones of this world's list on the server
  useEffect(() => {
    const old = loadSet(LS_DELETED);
    const here = reports.filter((r) => old.has(r.id)).map((r) => r.id).slice(0, 1000);
    if (here.length === 0) return;
    api.deleteReports(here)
      .then(() => {
        const left = loadSet(LS_DELETED);
        here.forEach((i) => left.delete(i));
        saveSet(LS_DELETED, left);
        onReportsChanged?.();
      })
      .catch(() => { /* still hidden; tried again next time */ });
  }, [reports, onReportsChanged]);

  // tabs of the original all lead to the same "all" list
  const nav = (e, target) => {
    if (go) return go(e, target);
    if (newTabClick(e)) return;
    if (e) e.preventDefault();
    setHashTarget(target);
    force((n) => n + 1);
  };

  return (
    <>
      <h2>Reports</h2>
      {deleteError && <div className="error_box">{deleteError}</div>}
      {notice && <div className="info_box">{notice}</div>}

      <ReportMetaContext.Provider value={{ meta, act }}>
      <table className="no_spacing" width="100%">
        <tbody>
          <tr>
            <td valign="top">
              <table className="vis modemenu" width="100">
                <tbody>
                  {REPORT_MODES.map(([m, label]) => (
                    <tr key={m}>
                      <td className={m === (FILTERING_MODES.includes(mode) ? mode : "all") ? "selected" : undefined} style={{ minWidth: 80 }}>
                        <a href={hashOf("report:" + m)} onClick={(e) => nav(e, "report:" + m)}>
                          {label + " "}
                        </a>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </td>
            <td valign="top" width="100%">
              {mode === "groups" && !viewed ? (
                <ReportFolders meta={meta} act={act} />
              ) : viewed && !isBattle(viewed) ? (
                <OtherReportView report={viewed} reports={visible} mode={mode} villages={villages} go={nav} popup={popup} onDelete={onDelete} />
              ) : viewed ? (
                <ReportView report={viewed} reports={visible} mode={mode} villages={villages} go={nav} popup={popup} onDelete={onDelete} onSelectVillage={onSelectVillage} currentVillageId={currentVillageId} />
              ) : (
                <ReportList reports={visible} mode={mode} villages={villages} go={nav} readIds={readIds} onDelete={onDelete} />
              )}
            </td>
          </tr>
        </tbody>
      </table>
      </ReportMetaContext.Provider>
      {viewed && popup.node}
    </>
  );
}

// mode=groups: the player's folders (the original's "Ordner").
function ReportFolders({ meta, act }) {
  const [name, setName] = useState("");
  const folders = meta?.folders ?? [];
  const count = (id) => Object.values(meta?.folderOf ?? {}).filter((f) => f === id).length;
  return (
    <>
      <table className="vis" width="100%">
        <tbody>
          <tr>
            <th>Folder</th>
            <th>Reports</th>
            <th />
          </tr>
          {folders.map((f) => (
            <tr key={f.id}>
              <td>{f.name}</td>
              <td>{count(f.id)}</td>
              <td><a href="#" onClick={(e) => { e.preventDefault(); act(() => api.deleteReportFolder(f.id)); }}>» Delete</a></td>
            </tr>
          ))}
          {folders.length === 0 && (
            <tr>
              <td colSpan="3">No folders yet.</td>
            </tr>
          )}
        </tbody>
      </table>
      <form onSubmit={(e) => { e.preventDefault(); if (name.trim()) act(() => api.createReportFolder(name.trim())).then((ok) => ok && setName("")); }}>
        <table className="vis">
          <tbody>
            <tr>
              <th>Create folder:</th>
              <td><input type="text" maxLength={40} value={name} onChange={(e) => setName(e.target.value)} /></td>
              <td><input className="btn" type="submit" value="OK" /></td>
            </tr>
          </tbody>
        </table>
      </form>
      <p>Deleting a folder keeps its reports; they go back to the main list.</p>
    </>
  );
}

// #report_public:<token>: a report another player published, read-only.
export function PublicReportScreen({ token, go }) {
  const villages = useVillages();
  const popup = useUnitPopup();
  const [report, setReport] = useState(null);
  const [error, setError] = useState(null);
  useEffect(() => {
    api.publicReport(token).then(setReport).catch((e) => setError(e.message));
  }, [token]);
  return (
    <>
      <h2>Reports</h2>
      {error && <div className="error_box">{error}</div>}
      {report && (isBattle(report)
        ? <ReportView report={report} reports={[report]} mode="all" villages={villages} go={go} popup={popup} />
        : <OtherReportView report={report} reports={[report]} mode="all" villages={villages} go={go} popup={popup} />)}
      {report && popup.node}
    </>
  );
}
