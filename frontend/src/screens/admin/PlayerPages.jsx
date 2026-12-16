// A player's reports, mail and achievements in one world, and the announcement mail to every player of a world.
import { useState } from "react";
import { api } from "../../api";
import { Btn, Card, Chip, ConfirmDialog, Empty, ErrorNote, Field, Loading, Modal, Notice, PageHead, Tabs, useToast } from "./kit.jsx";
import { fmtDate, plural, useLoad } from "./util.jsx";

const A = api.admin;

function Reports({ world, data, reload }) {
  const toast = useToast();
  const [confirm, setConfirm] = useState(null); // [ids] or "all"
  const del = async () => {
    try {
      const r = await A.deletePlayerReports(world.id, data.accountId, confirm === "all" ? [] : confirm);
      toast(`${plural(r.deleted, "report")} deleted.`);
      setConfirm(null);
      reload();
    } catch (e) {
      toast(e.message, "bad");
    }
  };
  return (
    <Card flush title="Reports" sub={plural(data.reports.length, "report")} actions={data.reports.length ? <Btn size="sm" variant="danger-ghost" icon="trash" onClick={() => setConfirm("all")}>Delete all</Btn> : null}>
      {data.reports.length ? (
        <table className="tbl">
          <thead>
            <tr><th>When</th><th>Kind</th><th>Attacker</th><th>Defender</th><th /></tr>
          </thead>
          <tbody>
            {data.reports.map((r) => (
              <tr key={r.id}>
                <td className="dim">{fmtDate(r.at)}</td>
                <td>{r.category}{r.defenderView ? <Chip>defender</Chip> : null}{r.outcome ? <Chip tone={r.outcome === "ATTACKER_WIN" ? "ok" : "bad"}>{r.outcome === "ATTACKER_WIN" ? "won" : "lost"}</Chip> : null}</td>
                <td>{r.attacker}</td>
                <td>{r.defender}</td>
                <td className="acts"><Btn size="sm" variant="danger-ghost" icon="trash" onClick={() => setConfirm([r.id])}>Delete</Btn></td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <Empty title="No reports" />
      )}
      {confirm ? (
        <ConfirmDialog title={confirm === "all" ? "Delete every report?" : "Delete this report?"} danger confirmLabel="Delete" onCancel={() => setConfirm(null)} onConfirm={del}>
          {confirm === "all" ? `All ${data.reports.length} reports of ${data.name} in ${world.name} are deleted.` : "The report is deleted for this player."}
        </ConfirmDialog>
      ) : null}
    </Card>
  );
}

function Mail({ world, data, reload }) {
  const toast = useToast();
  const [open, setOpen] = useState(null); // thread row
  const [messages, setMessages] = useState(null);
  const [confirm, setConfirm] = useState(null);
  const show = async (t) => {
    setOpen(t);
    setMessages(null);
    try {
      setMessages(await A.playerMail(world.id, data.accountId, t.id));
    } catch (e) {
      toast(e.message, "bad");
      setOpen(null);
    }
  };
  const del = async () => {
    try {
      await A.deletePlayerMail(world.id, data.accountId, confirm.id);
      toast("Conversation removed.");
      setConfirm(null);
      reload();
    } catch (e) {
      toast(e.message, "bad");
    }
  };
  return (
    <Card flush title="Mail" sub={plural(data.mail.length, "conversation")}>
      {data.mail.length ? (
        <table className="tbl">
          <thead>
            <tr><th>Subject</th><th>With</th><th className="num">Messages</th><th>Last</th><th /></tr>
          </thead>
          <tbody>
            {data.mail.map((t) => (
              <tr key={t.id}>
                <td><a href="#" onClick={(e) => { e.preventDefault(); show(t); }}>{t.subject}</a>{t.mass ? <Chip>circular</Chip> : null}</td>
                <td className="dim">{t.participants.filter((n) => n !== data.name).join(", ")}</td>
                <td className="num">{t.messages}</td>
                <td className="dim">{fmtDate(t.lastAt)}</td>
                <td className="acts"><Btn size="sm" variant="danger-ghost" icon="trash" onClick={() => setConfirm(t)}>Remove</Btn></td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <Empty title="No mail" />
      )}
      {open ? (
        <Modal title={open.subject} onClose={() => setOpen(null)} width={720} footer={<Btn onClick={() => setOpen(null)}>Close</Btn>}>
          {!messages ? <Loading /> : messages.map((m) => (
            <div key={m.id} style={{ marginBottom: 12 }}>
              <div className="dim"><strong>{m.author}</strong> · {fmtDate(m.at)}</div>
              <div style={{ whiteSpace: "pre-wrap" }}>{m.body}</div>
            </div>
          ))}
        </Modal>
      ) : null}
      {confirm ? (
        <ConfirmDialog title="Remove this conversation?" danger confirmLabel="Remove" onCancel={() => setConfirm(null)} onConfirm={del}>
          “{confirm.subject}” is removed from {data.name}’s mail. The other players keep their copy.
        </ConfirmDialog>
      ) : null}
    </Card>
  );
}

function Achievements({ world, data, reload }) {
  const toast = useToast();
  const set = async (a, level) => {
    try {
      await A.setPlayerAchievement(world.id, data.accountId, a.key, level);
      toast(`${a.name}: level ${level}.`);
      reload();
    } catch (e) {
      toast(e.message, "bad");
    }
  };
  const rows = data.achievements.filter((a) => a.available);
  return (
    <Card flush title="Achievements" sub="Setting a level changes the counter behind it, so achievements that share a counter change too.">
      <table className="tbl">
        <thead>
          <tr><th>Achievement</th><th className="num">Value</th><th>Level</th></tr>
        </thead>
        <tbody>
          {rows.map((a) => (
            <tr key={a.key}>
              <td><strong>{a.name}</strong><div className="dim">{a.description}</div></td>
              <td className="num">{a.value}</td>
              <td>
                <select className="inp" value={a.level} disabled={!a.editable} title={a.editable ? undefined : "Computed by the game (points, ranks, targets, years, tribe days)"} aria-label={"Level of " + a.name} onChange={(e) => set(a, Number(e.target.value))}>
                  {Array.from({ length: a.maxLevel + 1 }, (_, l) => <option key={l} value={l}>{l === 0 ? "none" : `${l} / ${a.maxLevel}`}</option>)}
                </select>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </Card>
  );
}

export function PlayerData({ world, accountId, go }) {
  const { data, error, reload } = useLoad(() => A.playerData(world.id, accountId), [world.id, accountId]);
  const [tab, setTab] = useState("reports");
  if (error) return <ErrorNote>{error}</ErrorNote>;
  if (!data) return <Loading />;
  const back = { href: `#admin/w/${world.id}/players`, label: "Players", onClick: (e) => { e.preventDefault(); go(`w/${world.id}/players`); } };
  return (
    <>
      <PageHead title={data.name} sub={`Reports, mail and achievements in ${world.name}.`} back={back} />
      <Tabs
        value={tab}
        onChange={setTab}
        tabs={[
          { value: "reports", label: "Reports", badge: data.reports.length || null },
          { value: "mail", label: "Mail", badge: data.mail.length || null },
          { value: "achievements", label: "Achievements" },
        ]}
      />
      {tab === "reports" ? <Reports world={world} data={data} reload={reload} /> : tab === "mail" ? <Mail world={world} data={data} reload={reload} /> : <Achievements world={world} data={data} reload={reload} />}
    </>
  );
}

export function WorldMail({ world }) {
  const toast = useToast();
  const [subject, setSubject] = useState("");
  const [body, setBody] = useState("");
  const [busy, setBusy] = useState(false);
  const [sent, setSent] = useState(null);
  const send = async () => {
    setBusy(true);
    try {
      const r = await A.mailAll(world.id, { subject, body });
      setSent(r.recipients);
      setSubject("");
      setBody("");
      toast(`Sent to ${plural(r.recipients, "player")}.`);
    } catch (e) {
      toast(e.message, "bad");
    } finally {
      setBusy(false);
    }
  };
  return (
    <>
      <PageHead title="Mail all players" sub={`One circular mail to every real player in ${world.name} (NPCs never read mail). It comes from your account.`} />
      {sent != null ? <Notice tone="ok">The last mail went to {plural(sent, "player")}.</Notice> : null}
      <Card>
        <div className="stack">
        <Field label="Subject" htmlFor="mail_subject">
          <input id="mail_subject" className="inp" type="text" maxLength={120} value={subject} onChange={(e) => setSubject(e.target.value)} />
        </Field>
        <Field label="Message" hint="BBCode works like in the game's mail." htmlFor="mail_body">
          <textarea id="mail_body" className="inp" rows={10} style={{ height: "auto", padding: "8px 11px", resize: "vertical" }} maxLength={8000} value={body} onChange={(e) => setBody(e.target.value)} />
        </Field>
        <div><Btn variant="primary" icon="mail" busy={busy} disabled={!subject.trim() || !body.trim()} onClick={send}>Send to everyone</Btn></div>
        </div>
      </Card>
    </>
  );
}

// ---- Troop movements of a world -------------------------------------------------------------------------------
export function WorldMovements({ world }) {
  const { data, error, reload } = useLoad(() => A.movements(world.id), [world.id]);
  const toast = useToast();
  const [q, setQ] = useState("");
  if (error) return <ErrorNote>{error}</ErrorNote>;
  if (!data) return <Loading />;
  const needle = q.trim().toLowerCase();
  const rows = needle
    ? data.filter((m) => [m.origin, m.originOwner, m.target, m.targetOwner, m.type].some((x) => String(x ?? "").toLowerCase().includes(needle)))
    : data;
  const recall = async (m) => {
    try {
      await A.recallMovement(m.id);
      toast(m.type === "RETURN" ? "The troops are home." : "The troops turned round.");
      reload();
    } catch (err) {
      toast(err.message, "bad");
    }
  };
  return (
    <>
      <PageHead title="Troop movements" sub={`Commands on the road in ${world.name}, the soonest first (at most 1000).`}
        actions={<Btn icon="refresh" onClick={reload}>Refresh</Btn>} />
      <Card flush actions={<input className="inp" placeholder="Filter by village, player or type" value={q} onChange={(e) => setQ(e.target.value)} />}>
        {rows.length ? (
          <table className="tbl">
            <thead>
              <tr><th>Type</th><th>From</th><th>To</th><th>Troops</th><th>Arrives</th><th /></tr>
            </thead>
            <tbody>
              {rows.map((m) => (
                <tr key={m.id}>
                  <td><Chip tone={m.type === "ATTACK" ? "bad" : m.type === "SUPPORT" ? "info" : "neutral"}>{m.type.toLowerCase()}</Chip></td>
                  <td>{m.origin}<div className="dim">{m.originOwner ?? "barbarian"}</div></td>
                  <td>{m.target}<div className="dim">{m.targetOwner ?? "barbarian"}</div></td>
                  <td className="dim">{Object.entries(m.units).map(([k, n]) => `${n} ${k.toLowerCase()}`).join(", ")}</td>
                  <td style={{ whiteSpace: "nowrap" }}>{fmtDate(m.arrivesAt)}</td>
                  <td className="acts">
                    <Btn size="sm" onClick={() => recall(m)}>{m.type === "RETURN" ? "Arrive now" : "Turn back"}</Btn>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : (
          <Empty title="No troops on the road">{needle ? "Nothing matches the filter." : "Nobody is moving troops in this world right now."}</Empty>
        )}
      </Card>
    </>
  );
}
