// train:mass / train:mass_decommission. The original has the tabs but no page (no template), so this uses the
// recruit page's game.css classes: one row of amounts that can be copied to every village, then one row per village.
import { useState } from "react";
import { api } from "../../api";
import { ID_TO_TYPE, RECRUIT_ORDER, UNIT_BY_ID, continentOf } from "../../lib/military";

export function MassTrain({ village, decommission, onDone }) {
  const villages = village.myVillages?.length ? village.myVillages : [{ ...village, units: village.units }];
  const [template, setTemplate] = useState({});
  const [amounts, setAmounts] = useState({}); // villageId -> unit id -> text
  const [results, setResults] = useState({}); // villageId -> text
  const [busy, setBusy] = useState(false);

  const num = (t) => Math.max(0, parseInt(t, 10) || 0);
  const setAmount = (vid, id, text) => setAmounts((a) => ({ ...a, [vid]: { ...a[vid], [id]: text } }));
  const fillAll = (e) => {
    e.preventDefault();
    setAmounts(Object.fromEntries(villages.map((v) => [v.id, { ...template }])));
  };

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    const out = {};
    for (const v of villages) {
      const orders = RECRUIT_ORDER.map((id) => [id, num(amounts[v.id]?.[id])]).filter(([, n]) => n > 0);
      if (!orders.length) continue;
      let done = 0;
      const errors = [];
      for (const [id, n] of orders) {
        try {
          await api.trainIn(v.id, ID_TO_TYPE[id], n, decommission);
          done += n;
        } catch (err) {
          errors.push(`${UNIT_BY_ID[id].name}: ${err.message}`);
        }
      }
      out[v.id] = [done ? `${done} ${decommission ? "to dismiss" : "queued"}` : "", ...errors].filter(Boolean).join(" · ");
    }
    setResults(out);
    setAmounts({});
    setBusy(false);
    onDone?.();
  };

  return (
    <form onSubmit={submit}>
      <p>
        {decommission
          ? "Dismiss units in several villages at once. Each village only dismisses units that are at home."
          : "Recruit in several villages at once. Each village checks its own buildings, research, resources and farm space."}
      </p>
      <table className="vis" width="100%">
        <tbody>
          <tr>
            <th>Village</th>
            {RECRUIT_ORDER.map((id) => (
              <th key={id} style={{ textAlign: "center" }}>
                <img src={`/graphic/unit/unit_${id}.png`} alt={UNIT_BY_ID[id].name} title={UNIT_BY_ID[id].name} />
              </th>
            ))}
            <th />
          </tr>
          <tr className="row_b">
            <td>
              <a href="#" onClick={fillAll}>» Insert into all villages</a>
            </td>
            {RECRUIT_ORDER.map((id) => (
              <td key={id}>
                <input type="text" style={{ width: 40 }} value={template[id] ?? ""} onChange={(e) => setTemplate({ ...template, [id]: e.target.value })} />
              </td>
            ))}
            <td />
          </tr>
          {villages.map((v, i) => (
            <tr key={v.id} className={i % 2 ? "row_b" : "row_a"}>
              <td className="nowrap">{`${v.name} (${v.x}|${v.y}) ${continentOf(v)}`}</td>
              {RECRUIT_ORDER.map((id) => (
                <td key={id}>
                  <input type="text" style={{ width: 40 }} value={amounts[v.id]?.[id] ?? ""} onChange={(e) => setAmount(v.id, id, e.target.value)} />
                  <br />
                  <small className="grey">{v.units?.[ID_TO_TYPE[id]] ?? 0}</small>
                </td>
              ))}
              <td style={{ minWidth: 180 }}><small>{results[v.id] ?? ""}</small></td>
            </tr>
          ))}
        </tbody>
      </table>
      <input className="btn" type="submit" value={busy ? "Working..." : decommission ? "Dismiss" : "Recruit"} disabled={busy} />
    </form>
  );
}
