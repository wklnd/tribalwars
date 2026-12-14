import { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import { api } from "../api";
import { UNITS, fmtDuration, onTime } from "../lib/data";
import { commandInfo, isOwnCommand } from "../lib/military";
import { Timer } from "../lib/ui";
import { queueEvents } from "./TrainScreen";
import { CommandName } from "./military/PlaceParts";
import {
  DEFAULT_ORDER, SCENE, WIDGET_TITLES, absInt, bigImageFile, greyInt, isNight, lsGet, lsSet, popCost, prodUnit,
  sceneLevels, visualImages,
} from "../lib/overview";
import { hashOf } from "../lib/nav";
import { setPref } from "../lib/prefs";

/* Mirrors templates/twlan/controllers/game/overview/*.php of the original game (rendered markup, ids, classes, texts).
   Behaviour that the original does in VillageOverview.js / upgrade_building.js is reproduced in React state. */

// attribute the original ships verbatim (e.g. "font-size:8px !important;", which React style objects can't express)
const rawStyle = (css) => (el) => {
  if (el) el.setAttribute("style", css);
};

/* ---------- jQuery.tooltip look-alike (UI.ToolTip) ---------- */
// Observed on the real overview: the headquarters shows its animated .gif while the build queue is not empty,
// the resource pits while that resource is below the warehouse capacity; nothing else is animated.
function animatedNow(b, village) {
  if (b.id === "main") return (village.buildQueue ?? []).length > 0;
  const res = { wood: village.wood, stone: village.clay, iron: village.iron }[b.id];
  return res !== undefined && res < village.warehouseCapacity;
}

function useTip() {
  const [tip, setTip] = useState(null);
  const props = (html) => ({
    onMouseEnter: (e) => setTip({ html, x: e.pageX, y: e.pageY }),
    onMouseMove: (e) => setTip({ html, x: e.pageX, y: e.pageY }),
    onMouseLeave: () => setTip(null),
    onClick: () => setTip(null),
  });
  const node =
    tip && typeof document !== "undefined"
      ? createPortal(
          <div id="tooltip" className="tooltip-style" style={{ display: "block", left: tip.x + 15, top: tip.y + 15 }}>
            <h3 dangerouslySetInnerHTML={{ __html: tip.html }} />
            <div className="body" style={{ display: "none" }} />
            <div className="url" style={{ display: "none" }} />
          </div>,
          document.body,
        )
      : null;
  return [props, node];
}

const resSpan = (type, amount) => `<span class='icon header ${type}'></span> ${amount}`;

/* ---------- widget shell ("index.php") ---------- */
// Public API used by other screens: <Widget id title>children</Widget>
export function Widget({ id, title, children, open: openProp, onToggle, dragProps }) {
  const [openLocal, setOpenLocal] = useState(true);
  const open = openProp ?? openLocal;
  const toggle = onToggle ?? (() => setOpenLocal((o) => !o));
  return (
    <div id={"show_" + id} className="vis moveable widget" {...(dragProps?.wrapper ?? {})}>
      <h4 {...(dragProps?.handle ?? {})}>
        <img
          ref={rawStyle("float: right; cursor: pointer;")}
          onClick={toggle}
          src={open ? "/graphic/minus.png" : "/graphic/plus.png"}
          alt=""
        />
        {title}
      </h4>
      <div style={{ display: open ? "block" : "none" }}>{children}</div>
    </div>
  );
}

function HiddenWidget({ id, dragProps }) {
  return (
    <div
      id={"show_" + id}
      className="vis moveable hidden_widget"
      ref={rawStyle("display:none;")}
      {...(dragProps?.wrapper ?? {})}
    >
      <h4>{WIDGET_TITLES[id]}</h4>
    </div>
  );
}

/* ---------- summary (visual) ---------- */
// when a queue runs empty: the running order at completesAt, the waiting ones one after another
function chainedEnd(queue, now) {
  let finish = null;
  for (const q of queue) {
    finish = q.completesAt ? new Date(q.completesAt).getTime() : (finish ?? now) + (q.durationSeconds ?? 0) * 1000;
  }
  return finish;
}

// end of the whole queue of building b (build queue for the headquarters, recruit queues, research), or null
function queueEnd(b, village, now) {
  if (b.id === "main") return chainedEnd(village.buildQueue ?? [], now);
  if (b.id === "smith") return chainedEnd(village.researchQueue ?? [], now);
  const ends = queueEvents(village, now).filter((e) => e.building === b.id).map((e) => e.finish);
  return ends.length ? Math.max(...ends) : null;
}

function extraInfo(b, ctx) {
  const { village, fetchedAt, strong } = ctx;
  const now = Date.now();
  // the building under construction shows when its own order is done, apart from the end of the whole queue (#72),
  // which stays on the headquarters (and on recruit / research buildings)
  const building = (village.buildQueue ?? []).find((q) => q.completesAt && q.type === b.type);
  const buildEnd = building ? new Date(building.completesAt).getTime() : null;
  const end = queueEnd(b, village, now);
  const ends = [buildEnd, end].filter((t, i, all) => t != null && all.indexOf(t) === i);
  if (ends.length) {
    const show = (t) => (t <= now ? <span className="warn">overdue</span> : <Timer target={new Date(t).toISOString()} />);
    return ends.length === 1 ? show(ends[0]) : (
      <>
        {show(ends[0])}
        <br />
        <span title="Whole queue">{show(ends[1])}</span>
      </>
    );
  }
  if (b.id === "storage") {
    const cap = village.warehouseCapacity;
    const rows = [
      [village.wood, village.woodPerHour],
      [village.clay, village.clayPerHour],
      [village.iron, village.ironPerHour],
    ];
    if (rows.some(([v]) => v >= cap)) {
      return strong ? <strong className="warn">full</strong> : <span className="warn">full</span>;
    }
    const secs = Math.min(...rows.filter(([, r]) => r > 0).map(([v, r]) => ((cap - v) / r) * 3600));
    if (!Number.isFinite(secs)) return null;
    return <Timer target={new Date(fetchedAt + secs * 1000).toISOString()} />;
  }
  return null;
}

function upgradeLabelHtml(b, info, surcharge) {
  const next = info.level + 1;
  return (
    resSpan("wood", info.nextWood) + " " + resSpan("stone", info.nextClay) + " " + resSpan("iron", info.nextIron) +
    (surcharge > 0 ? ` <span style="color:#b40000;font-size:0.85em">(+${surcharge}%)</span>` : "") +
    `<br />Villagers needed: ${popCost(b, next + (info.queuedLevels ?? 0))}` +
    `<br />Building time: ${fmtDuration(info.nextSeconds * 1000)}`
  );
}

function VillageScene({ ctx, levels, showLevels, upgradeMode, canUpgrade, go, onUpgrade, npcs }) {
  const { village } = ctx;
  const [tipProps, tipNode] = useTip();
  const night = village.night ?? isNight();
  // at night the village scene uses the original's graphic/visual_night set (two files only exist by day)
  const dir = night ? "visual_night" : "visual";
  const dayFallback = (e) => {
    if (e.currentTarget.src.includes("/visual_night/")) e.currentTarget.src = e.currentTarget.src.replace("/visual_night/", "/visual/");
  };
  const d = new Date();
  const christmas = d.getMonth() === 11 && d.getDate() >= 23;
  return (
    <div className="widget_content" style={{ display: "block" }}>
      <div id="buildings_visual" ref={rawStyle("position:relative; margin: 5px; width: 600px;")}>
        <img width="600" height="418" src={`/graphic/${dir}/back_none.jpg`} alt="" onError={dayFallback} />
        <img className="p_church" src={`/graphic/${dir}/church_disabled.png`} alt="" onError={dayFallback} />
        {christmas && <img className="christmas_tree" src={`/graphic/${dir}/christmas_tree.png`} alt="" onError={dayFallback} />}
        {SCENE.flatMap((b) =>
          visualImages(b, levels[b.id].level, animatedNow(b, village), levels[b.id].queued).map(([cls, file]) => (
            <img key={b.id + cls} className={cls} src={`/graphic/${dir}/` + file} alt={b.name} onError={dayFallback} />
          )),
        )}
        {npcs.map((n) => (
          <img key={n} className={"npc_" + n} src={`/graphic/${dir}/${n}.gif`} alt="" onError={dayFallback} />
        ))}
        <img className="empty" src="/graphic/map/empty.png" alt="" useMap="#map" style={upgradeMode ? { display: "none" } : undefined} />
        <map name="map" id="map">
          {SCENE.filter((b) => levels[b.id].level > 0).map((b) => (
            <area
              key={b.id}
              id={"map_" + b.id}
              shape="poly"
              coords={b.shape}
              href="#"
              alt={b.name}
              title={b.name}
              onClick={(e) => go(e, b.screen)}
            />
          ))}
        </map>
        {SCENE.map((b) => {
          const { level, queued } = levels[b.id];
          const exists = level > 0;
          const upgradable = upgradeMode && showLevels && canUpgrade[b.id];
          const labelClass = [night ? "label_night" : "label", !exists && queued === 0 ? "label_no_lvl" : "", upgradable ? "can_upgrade" : ""]
            .filter(Boolean)
            .join(" ");
          const tip = upgradable ? tipProps(upgradeLabelHtml(b, { ...levels[b.id].info, level, queuedLevels: queued }, ctx.village.buildQueueSurcharge)) : {};
          return (
            <div
              key={b.id}
              id={"l_" + b.id}
              className={"l_" + b.id}
              style={{ display: "inline" }}
              title={upgradable ? "" : b.name}
            >
              {showLevels && (
                <div
                  className={labelClass}
                  style={upgradable && !exists ? { display: "block" } : undefined}
                  {...tip}
                  onClick={upgradable ? (e) => { e.preventDefault(); onUpgrade(b); } : undefined}
                >
                  {/* a building still being built for the first time shows "0 +1", not an empty box (#116) */}
                  {(exists || queued > 0) && (
                    <a href={hashOf(b.screen)} onClick={(e) => (upgradable ? e.preventDefault() : go(e, b.screen))}>
                      <img src={`/graphic/buildings/${b.id}.png`} className="middle" alt={b.name} />
                      {` ${level} `}
                      <span className="building_order_level">{absInt(queued)}</span>
                    </a>
                  )}
                  <br />
                  <span className="building_extra" ref={rawStyle("font-size:8px !important; font-weight:bold")}>
                    {extraInfo(b, ctx)}
                  </span>
                  {upgradable && (
                    <img
                      src="/graphic/overview/build_big.png"
                      style={{ display: "inline" }}
                      id={"hammer_" + b.id}
                      className="upgrade_hammer"
                      alt=""
                    />
                  )}
                </div>
              )}
            </div>
          );
        })}
        {tipNode}
      </div>
    </div>
  );
}

/* ---------- summary (classical) ---------- */
function ClassicalOverview({ ctx, levels, canUpgrade, go, onUpgrade }) {
  const [tipProps, tipNode] = useTip();
  const built = SCENE.filter((b) => levels[b.id].level > 0);
  const anyBuildable = built.some((b) => canUpgrade[b.id]);
  return (
    <>
      <table className="vis" width="100%">
        <tbody>
          {built.map((b) => {
            const { level, queued, info } = levels[b.id];
            const html = canUpgrade[b.id]
              ? `Wood: ${info.nextWood}, Clay: ${info.nextClay}, Iron: ${info.nextIron}` +
                (ctx.village.buildQueueSurcharge > 0 ? ` <span style="color:#b40000">(+${ctx.village.buildQueueSurcharge}%)</span>` : "") +
                `, <br/>Population: ${popCost(b, level + queued + 1)} <br/>Building time: ${info.nextSeconds}`
              : "";
            return (
              <tr key={b.id} id={"l_" + b.id}>
                {anyBuildable && (
                  <td>
                    {canUpgrade[b.id] && (
                      <a
                        className="upgrade_level"
                        id={"upgrade_level_" + b.id}
                        href="#"
                        {...tipProps(html)}
                        onClick={(e) => { e.preventDefault(); onUpgrade(b); }}
                      >
                        <img src="/graphic/overview/build.png" alt="Construct" />
                      </a>
                    )}
                  </td>
                )}
                <td width="240">
                  <a href={hashOf(b.screen)} onClick={(e) => go(e, b.screen)}>
                    <img src={`/graphic/buildings/${b.id}.png`} alt="" />
                    {" " + b.name + " "}
                  </a>
                  {`(Level ${level}`}
                  <small id={"order_level_" + b.id}>{absInt(queued)}</small>
                  {")"}
                </td>
                <td className="building_extra">{extraInfo(b, { ...ctx, strong: true })}</td>
              </tr>
            );
          })}
        </tbody>
      </table>
      {tipNode}
    </>
  );
}

function Summary({ ctx, levels, go, onBuild, busy, visual, setVisual, showLevels, setShowLevels }) {
  const { village } = ctx;
  const [upgradeMode, setUpgradeMode] = useState(() => lsGet("upgrade_buildings", null) != null);
  // the original's get_possible_building_upgrades
  const canUpgrade = {};
  for (const b of SCENE) {
    const info = levels[b.id].info;
    canUpgrade[b.id] =
      !!info && !info.maxedOrQueued && !info.demolishing && village.wood >= info.nextWood && village.clay >= info.nextClay && village.iron >= info.nextIron;
  }
  const onUpgrade = (b) => {
    if (!busy && b.type) onBuild(b.type);
  };
  const [npcs] = useState(() => ["juggler", "guard", "conversation"].filter(() => Math.floor(Math.random() * 6) === 0));

  if (!visual) {
    return (
      <>
        <ClassicalOverview ctx={ctx} levels={levels} canUpgrade={canUpgrade} go={go} onUpgrade={onUpgrade} />
        <div className="vis_item">
          <a
            href="#"
            onClick={(e) => {
              e.preventDefault();
              setVisual(true);
            }}
          >
            switch to graphical village overview
          </a>
        </div>
      </>
    );
  }
  return (
    <>
      <table width="100%">
        <tbody>
          <tr>
            <td>
              <a
                href="#"
                onClick={(e) => {
                  e.preventDefault();
                  setShowLevels(!showLevels);
                }}
              >
                {showLevels ? "Hide upgrade levels" : "Show upgrade levels"}
              </a>
            </td>
            <td style={{ textAlign: "center" }}>
              <a
                href="#"
                onClick={(e) => {
                  e.preventDefault();
                  if (upgradeMode) lsSet("upgrade_buildings", null);
                  else lsSet("upgrade_buildings", 1);
                  setUpgradeMode(!upgradeMode);
                }}
              >
                Upgrade buildings
              </a>
            </td>
            <td align="right">
              <a
                href="#"
                onClick={(e) => {
                  e.preventDefault();
                  setVisual(false);
                }}
              >
                to classical village overview
              </a>
            </td>
          </tr>
        </tbody>
      </table>
      <VillageScene
        ctx={ctx}
        levels={levels}
        showLevels={showLevels}
        upgradeMode={upgradeMode}
        canUpgrade={canUpgrade}
        go={go}
        onUpgrade={onUpgrade}
        npcs={npcs}
      />
    </>
  );
}

/* ---------- other widgets ---------- */
function Prod({ village }) {
  return (
    <table width="100%">
      <tbody>
        {[
          ["wood", "Wood", village.woodPerHour],
          ["stone", "Clay", village.clayPerHour],
          ["iron", "Iron", village.ironPerHour],
        ].map(([icon, label, perHour]) => {
          const { unit, value } = prodUnit(perHour, village.prodToSeconds, village.prodToMinutes);
          return (
            <tr key={icon} className="nowrap">
              <td width="70">
                <span className={"icon header " + icon} />
                {" " + label + " "}
              </td>
              <td>
                <strong>
                  {greyInt(value, icon).map((p) =>
                    typeof p === "string" ? p : <span key={p.key} className="grey">.</span>,
                  )}
                </strong>
                {` per ${unit} `}
              </td>
            </tr>
          );
        })}
      </tbody>
    </table>
  );
}

// Every unit in the village, support included (like the original); the support stationed here (tribe-mates' or from the
// player's other villages) follows in brackets and leads to the rally point's Troops page, where it can be sent back.
function Units({ village, go }) {
  const support = {};
  for (const army of village.stationed ?? []) {
    for (const [type, n] of Object.entries(army.units ?? {})) support[type] = (support[type] ?? 0) + n;
  }
  return (
    <table className="vis" width="100%">
      <tbody>
        {Object.entries(UNITS)
          .filter(([type]) => (village.units[type] ?? 0) > 0 || (support[type] ?? 0) > 0)
          .map(([type, u]) => (
            <tr key={type}>
              <td>
                <img src={`/graphic/unit/unit_${u.id}.png`} alt="" />
                <strong>{(village.units[type] ?? 0) + (support[type] ?? 0)}</strong>
                {support[type] > 0 && (
                  <>
                    {" "}
                    <a href={hashOf("place:units")} title={`${village.units[type] ?? 0} own, ${support[type]} support from other villages`}
                      onClick={(e) => go(e, "place:units")}>
                      ({support[type]})
                    </a>
                  </>
                )}
                {" " + u.name}
              </td>
            </tr>
          ))}
        <tr>
          <td>
            <a href={hashOf("train")} onClick={(e) => go(e, "train")}>» recruit</a>
          </td>
        </tr>
      </tbody>
    </table>
  );
}

function BuildQueue({ village, onCancelBuild }) {
  return (
    <table width="100%" id="overview_buildqueue" className="vis">
      <tbody>
        {(village.buildQueue ?? []).map((q, i) => {
          const b = SCENE.find((x) => x.type === q.type);
          const info = (village.buildings ?? []).find((x) => x.type === q.type);
          const active = !!q.completesAt;
          const remaining = active ? new Date(q.completesAt).getTime() - Date.now() : null;
          // duration of a not yet started order: scale the next-level time by the original's 1.2 time factor
          const waitingSecs = q.durationSeconds ?? (info ? Math.round(info.nextSeconds * 1.2 ** (q.targetLevel - (info.level + (village.buildQueue ?? []).filter((x) => x.type === q.type && !x.demolish).length + 1))) : 0);
          return (
            <tr key={i} className="queueRow" style={{ height: 50 }}>
              <td width="40px" align="center">
                <img width="40" src={"/graphic/big_buildings/" + bigImageFile(b, q.targetLevel)} alt={b.name} />
              </td>
              <td>
                {q.demolish ? `${b.name} (demolish)` : b.name}
                <br />
                <span className={active ? (remaining <= 0 ? "warn small" : "timer small") : "small"}>
                  {active ? (remaining <= 0 ? "overdue" : fmtDuration(remaining)) : fmtDuration(waitingSecs * 1000)}
                </span>
              </td>
              <td align="center">
                <a
                  className="cancel-icon solo evt-confirm"
                  href="#"
                  onClick={(e) => {
                    e.preventDefault();
                    onCancelBuild?.(q);
                  }}
                />
                {"   "}
              </td>
            </tr>
          );
        })}
      </tbody>
    </table>
  );
}

function Commands({ rows, go, title, onRename }) {
  return (
    <table className="vis" style={{ width: "100%" }}>
      <tbody>
        <tr>
          <th width="52%">
            {title + " ("}
            <span className="command-list-count">{rows.length}</span>
            {")"}
          </th>
          <th width="33%">Arrival</th>
          <th width="15%">Arrival in</th>
        </tr>
        {rows.map((m) => (
          <tr key={m.type + m.id}>
            <td>
              <img src={`/graphic/command/${m.icon}.png`} alt="" /> <CommandName m={m} go={go} onRename={onRename} />
            </td>
            <td>{onTime(m.arrivesAt)}</td>
            <td>
              <Timer target={m.arrivesAt} />
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

// the village's note (#104): shown above "» edit", which opens a text box in place
function Notes({ villageId }) {
  const [note, setNote] = useState({ villageId: null, text: "" });
  const [draft, setDraft] = useState(null); // null = not editing
  const [error, setError] = useState(null);
  useEffect(() => {
    let alive = true;
    api.villageNote().then((n) => alive && setNote({ villageId, text: n.text })).catch(() => {});
    return () => { alive = false; };
  }, [villageId]);
  const text = note.villageId === villageId ? note.text : "";
  const save = async () => {
    try {
      const n = await api.saveVillageNote(draft);
      setNote({ villageId, text: n.text });
      setDraft(null);
      setError(null);
    } catch (e) {
      setError(e.message);
    }
  };
  return (
    <table width="100%">
      <tbody>
        <tr style={text && draft == null ? undefined : { display: "none" }}>
          <td id="village_note" style={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>{text}</td>
        </tr>
        {draft == null ? (
          <tr>
            <td>
              <a id="edit_notes_link" href="#" onClick={(e) => { e.preventDefault(); setDraft(text); }}>» edit</a>
            </td>
          </tr>
        ) : (
          <tr>
            <td>
              {error && <div className="error">{error}</div>}
              <textarea id="village_note_text" rows={6} style={{ width: "97%" }} maxLength={4000} autoFocus value={draft} onChange={(e) => setDraft(e.target.value)} />
              <br />
              <input type="button" className="btn" id="village_note_save" value="Save" onClick={save} />{" "}
              <a href="#" onClick={(e) => { e.preventDefault(); setDraft(null); setError(null); }}>Cancel</a>
            </td>
          </tr>
        )}
      </tbody>
    </table>
  );
}

// the village's groups (#122): which groups it is in, "» edit" ticks them in place; groups themselves are made
// under Overviews > Groups
function Groups({ village, groups, go }) {
  const [draft, setDraft] = useState(null); // ids being ticked, null = not editing
  const [error, setError] = useState(null);
  const all = groups?.groups ?? [];
  const mine = all.filter((g) => g.villageIds.includes(village.id));
  const save = async () => {
    try {
      await groups.actions.assign(village.id, draft);
      setDraft(null);
      setError(null);
    } catch (e) {
      setError(e.message);
    }
  };
  return (
    <table width="100%" id="overview_groups">
      <tbody>
        {draft == null ? (
          <tr>
            <td>
              {mine.length ? mine.map((g) => g.name).join(", ") : <span className="grey">No groups</span>}
            </td>
          </tr>
        ) : (
          <tr>
            <td>
              {error && <div className="error">{error}</div>}
              {all.length === 0 && <p className="small">You have no groups yet.</p>}
              {all.map((g) => (
                <label key={g.id} style={{ display: "block" }}>
                  <input
                    type="checkbox"
                    checked={draft.includes(g.id)}
                    onChange={(e) => setDraft(e.target.checked ? [...draft, g.id] : draft.filter((x) => x !== g.id))}
                  />{" "}
                  {g.name}
                </label>
              ))}
              {all.length > 0 && <input type="button" className="btn" id="overview_groups_save" value="Save" onClick={save} />}{" "}
              <a href="#" onClick={(e) => { e.preventDefault(); setDraft(null); setError(null); }}>Cancel</a>
            </td>
          </tr>
        )}
        <tr>
          <td>
            {draft == null && (
              <>
                <a id="overview_groups_edit" href="#" onClick={(e) => { e.preventDefault(); setDraft(mine.map((g) => g.id)); }}>» edit</a>{" "}
              </>
            )}
            <a id="overview_groups_manage" href={hashOf("overview_villages:groups")} onClick={(e) => go(e, "overview_villages:groups")}>» manage groups</a>
          </td>
        </tr>
      </tbody>
    </table>
  );
}

/* ---------- page ---------- */
export function OverviewScreen({ village, go, onBuild, busy, onCancelBuild, onRenameCommand, groups, fetchedAt }) {
  const [visual, setVisualState] = useState(() => lsGet("twlan_ov_visual", true));
  const [showLevels, setShowLevelsState] = useState(() => lsGet("twlan_ov_labels", true));
  const [order, setOrder] = useState(() => lsGet("twlan_ov_order", DEFAULT_ORDER));
  const [collapsed, setCollapsed] = useState(() => lsGet("twlan_ov_collapsed", {}));
  const [dragId, setDragId] = useState(null);

  const setVisual = (v) => { setPref("twlan_ov_visual", v); setVisualState(v); };
  const setShowLevels = (v) => { setPref("twlan_ov_labels", v); setShowLevelsState(v); };
  const saveOrder = (o) => { lsSet("twlan_ov_order", o); setOrder(o); };
  const toggle = (id) => {
    const next = { ...collapsed, [id]: !collapsed[id] };
    lsSet("twlan_ov_collapsed", next);
    setCollapsed(next);
  };

  const levels = sceneLevels(village);
  const ctx = { village, fetchedAt: fetchedAt ?? Date.now() };
  const commands = [...village.outgoingMovements, ...village.incomingMovements]
    .map((m) => ({ ...m, ...commandInfo(m) }))
    .sort((a, b) => new Date(a.arrivesAt) - new Date(b.arrivesAt));
  const own = commands.filter(isOwnCommand);
  const incoming = commands.filter((m) => !isOwnCommand(m));

  // widget id -> { active, body } | null (null = the original's template renders nothing -> widget is skipped)
  const widget = (id) => {
    switch (id) {
      case "summary":
        return {
          active: true,
          body: (
            <Summary
              ctx={ctx}
              levels={levels}
              go={go}
              onBuild={onBuild}
              busy={busy}
              visual={visual}
              setVisual={setVisual}
              showLevels={showLevels}
              setShowLevels={setShowLevels}
            />
          ),
        };
      case "outgoingUnits":
        return own.length > 0 ? { active: true, body: <Commands rows={own} go={go} title="Own commands" onRename={onRenameCommand} /> } : null;
      case "incomingUnits":
        return incoming.length > 0 ? { active: true, body: <Commands rows={incoming} go={go} title="Incoming troops" onRename={onRenameCommand} /> } : null;
      case "prod":
        return { active: true, body: <Prod village={village} /> };
      case "units":
        return { active: true, body: <Units village={village} go={go} /> };
      case "buildqueue":
        return (village.buildQueue ?? []).length > 0
          ? { active: true, body: <BuildQueue village={village} onCancelBuild={onCancelBuild} /> }
          : { active: false };
      case "groups":
        return groups ? { active: true, body: <Groups village={village} groups={groups} go={go} /> } : { active: false };
      case "notes":
        return { active: true, body: <Notes villageId={village.id} /> };
      default:
        return { active: false }; // newbie, loyalty, belief, flags
    }
  };

  const move = (col, beforeId) => {
    if (!dragId || dragId === beforeId) return;
    const next = {};
    for (const [c, ids] of Object.entries(order)) next[c] = ids.filter((x) => x !== dragId);
    const list = next[col];
    const at = beforeId ? list.indexOf(beforeId) : -1;
    if (at >= 0) list.splice(at, 0, dragId);
    else list.push(dragId);
    setDragId(null);
    saveOrder(next);
  };

  const renderWidget = (id) => {
    const w = widget(id);
    if (!w) return null;
    const dragProps = {
      wrapper: {
        onDragOver: (e) => dragId && e.preventDefault(),
        onDrop: (e) => {
          e.preventDefault();
          e.stopPropagation();
          move(Object.keys(order).find((c) => order[c].includes(id)), id);
        },
      },
      handle: { draggable: true, onDragStart: () => setDragId(id), onDragEnd: () => setDragId(null) },
    };
    if (!w.active) return <HiddenWidget key={id} id={id} dragProps={dragProps} />;
    return (
      <Widget key={id} id={id} title={WIDGET_TITLES[id]} open={!collapsed["show_" + id]} onToggle={() => toggle("show_" + id)} dragProps={dragProps}>
        {w.body}
      </Widget>
    );
  };

  return (
    <>
      <table cellSpacing="0" cellPadding="0" id="overviewtable" align="center">
        <tbody>
          <tr>
            {["leftcolumn", "rightcolumn"].map((col) => (
              <td
                key={col}
                valign="top"
                id={col}
                width="620"
                onDragOver={(e) => dragId && e.preventDefault()}
                onDrop={(e) => {
                  e.preventDefault();
                  move(col, null);
                }}
              >
                {order[col].map(renderWidget)}
              </td>
            ))}
          </tr>
        </tbody>
      </table>
      <table style={{ width: "100%", textAlign: "center" }}>
        <tbody>
          <tr>
            <td style={{ textAlign: "left" }}>
              <a
                href="#"
                onClick={(e) => {
                  e.preventDefault();
                  lsSet("twlan_ov_order", null);
                  lsSet("twlan_ov_collapsed", null);
                  setOrder(DEFAULT_ORDER);
                  setCollapsed({});
                }}
              >
                » Reset overview
              </a>
            </td>
          </tr>
        </tbody>
      </table>
    </>
  );
}
