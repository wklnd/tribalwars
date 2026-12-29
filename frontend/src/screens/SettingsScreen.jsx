// screen=settings: Profile (text, location, birthday), Settings (account-wide options, lib/prefs.js), Change password,
// Vacation mode, Delete account and Block player (blocked mail senders). The original has none of these pages, so they use game.css classes only.
import { useEffect, useState } from "react";
import { api } from "../api";
import { PictureEditor } from "./ProfilePicture";
import { ModeMenu } from "../lib/ui";
import { BlockedSenders } from "./MailScreen";
import { hashOf } from "../lib/nav";
import { PREFS, getPref, setPref } from "../lib/prefs";
import { QUICKBAR_PRESETS, saveQuickbar, useQuickbar } from "../lib/quickbar";

export const ISSUES_URL = "https://github.com/wklnd/tribalwars/issues";

const MODES = [
  ["profile", "Profile"],
  ["settings", "Settings"],
  ["change_passwd", "Change password"],
  ["vacation", "Vacation mode"],
  ["delete", "Delete account"],
  ["block", "Block player"],
  ["quickbar", "Edit quick bar"],
];

function ProfileForm({ go }) {
  const [pictureVersion, setPictureVersion] = useState(null);
  const [form, setForm] = useState(null);
  const [message, setMessage] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    api.player("me").then((p) => {
      setPictureVersion(p.pictureVersion);
      setForm({ description: p.description, location: p.location, birthday: p.birthday });
    }).catch((e) => setError(e.message));
  }, []);

  if (!form) return error ? <div className="error_box">{error}</div> : <p>Loading…</p>;
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });
  const save = async (e) => {
    e.preventDefault();
    setError(null);
    setMessage(null);
    try {
      await api.editProfile(form);
      setMessage("Your profile was saved.");
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <form onSubmit={save}>
      {error && <div className="error_box">{error}</div>}
      {message && <div className="success_box" style={{ padding: 4 }}>{message}</div>}
      <table className="vis" width="100%">
        <tbody>
          <tr>
            <th colSpan="2">Profile</th>
          </tr>
          <PictureEditor initialVersion={pictureVersion} />
          <tr>
            <td>Birthday:</td>
            <td><input type="date" value={form.birthday} onChange={set("birthday")} /></td>
          </tr>
          <tr>
            <td>Location:</td>
            <td><input type="text" maxLength="60" size="30" value={form.location} onChange={set("location")} /></td>
          </tr>
          <tr>
            <td valign="top">Personal text:</td>
            <td><textarea rows="12" cols="60" maxLength="4000" value={form.description} onChange={set("description")} /></td>
          </tr>
          <tr>
            <td />
            <td>
              <input className="btn" type="submit" value="Save" />{" "}
              <a href={hashOf("info_player")} onClick={(e) => go(e, "info_player")}>» View profile</a>
            </td>
          </tr>
        </tbody>
      </table>
    </form>
  );
}

function useSubmit(action) {
  const [message, setMessage] = useState(null);
  const [error, setError] = useState(null);
  const submit = async (e) => {
    e.preventDefault();
    setError(null);
    setMessage(null);
    try {
      setMessage(await action());
    } catch (err) {
      setError(err.message);
    }
  };
  const boxes = (
    <>
      {error && <div className="error_box">{error}</div>}
      {message && <div className="success_box" style={{ padding: 4 }}>{message}</div>}
    </>
  );
  return [submit, boxes];
}

function PrefsForm() {
  const [values, setValues] = useState(() => Object.fromEntries(PREFS.map(([k]) => [k, getPref(k)])));
  const toggle = (k) => {
    setValues({ ...values, [k]: !values[k] });
    setPref(k, !values[k]);
  };
  return (
    <table className="vis" width="100%">
      <tbody>
        <tr>
          <th>Settings</th>
        </tr>
        {PREFS.map(([k, label]) => (
          <tr key={k}>
            <td>
              <label>
                <input type="checkbox" checked={!!values[k]} onChange={() => toggle(k)} /> {label}
              </label>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

function QuickbarForm() {
  const items = useQuickbar();
  const [pick, setPick] = useState(QUICKBAR_PRESETS[0][1]);
  const save = saveQuickbar;
  const move = (i, d) => {
    const next = [...items];
    [next[i], next[i + d]] = [next[i + d], next[i]];
    save(next);
  };
  const add = (e) => {
    e.preventDefault();
    const p = QUICKBAR_PRESETS.find(([, screen]) => screen === pick);
    if (p && items.length < 20) save([...items, { name: p[0], screen: p[1], icon: p[2] }]);
  };
  return (
    <>
      <table className="vis" width="100%">
        <tbody>
          <tr>
            <th>Entry</th>
            <th colSpan="3" />
          </tr>
          {items.map((q, i) => (
            <tr key={i}>
              <td>{q.icon && <img src={`/graphic/buildings/${q.icon}.png`} className="middle" alt="" />} {q.name}</td>
              <td>{i > 0 && <a href="#" onClick={(e) => { e.preventDefault(); move(i, -1); }}>▲</a>}</td>
              <td>{i < items.length - 1 && <a href="#" onClick={(e) => { e.preventDefault(); move(i, 1); }}>▼</a>}</td>
              <td><a href="#" onClick={(e) => { e.preventDefault(); save(items.filter((_, j) => j !== i)); }}>» Delete</a></td>
            </tr>
          ))}
          {items.length === 0 && (
            <tr>
              <td colSpan="4">The quick bar is empty, so it is hidden.</td>
            </tr>
          )}
        </tbody>
      </table>
      <form onSubmit={add}>
        <table className="vis">
          <tbody>
            <tr>
              <th>Add entry:</th>
              <td>
                <select value={pick} onChange={(e) => setPick(e.target.value)}>
                  {QUICKBAR_PRESETS.map(([name, screen]) => <option key={screen} value={screen}>{name}</option>)}
                </select>
              </td>
              <td><input className="btn" type="submit" value="Add" /></td>
            </tr>
          </tbody>
        </table>
      </form>
    </>
  );
}

function PasswordForm({ onChanged }) {
  const [f, setF] = useState({ current: "", password: "", confirm: "" });
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  const [submit, boxes] = useSubmit(async () => {
    if (f.password !== f.confirm) throw new Error("The password must be entered twice, and be exactly the same.");
    const { token } = await api.changePassword(f.current, f.password);
    onChanged?.(token);
    setF({ current: "", password: "", confirm: "" });
    return "Your password was changed. Other browsers have been logged out.";
  });
  return (
    <form onSubmit={submit}>
      {boxes}
      <table className="vis">
        <tbody>
          <tr>
            <th colSpan="2">Change password</th>
          </tr>
          <tr>
            <td>Current password:</td>
            <td><input type="password" autoComplete="current-password" value={f.current} onChange={set("current")} /></td>
          </tr>
          <tr>
            <td>New password:</td>
            <td><input type="password" autoComplete="new-password" maxLength="50" value={f.password} onChange={set("password")} /></td>
          </tr>
          <tr>
            <td>Repeat password:</td>
            <td><input type="password" autoComplete="new-password" maxLength="50" value={f.confirm} onChange={set("confirm")} /></td>
          </tr>
          <tr>
            <td />
            <td><input className="btn" type="submit" value="Change" /></td>
          </tr>
        </tbody>
      </table>
    </form>
  );
}

function VacationForm() {
  const [since, setSince] = useState(undefined);
  useEffect(() => {
    api.vacation().then((v) => setSince(v.since ?? null)).catch(() => setSince(null));
  }, []);
  const [submit, boxes] = useSubmit(async () => {
    const v = await api.setVacation(!since);
    setSince(v.since ?? null);
    return v.on ? "Vacation mode is on." : "Vacation mode is off.";
  });
  if (since === undefined) return <p>Loading…</p>;
  return (
    <form onSubmit={submit}>
      {boxes}
      <table className="vis">
        <tbody>
          <tr>
            <th>Vacation mode</th>
          </tr>
          <tr>
            <td>
              While vacation mode is on, nobody can attack your villages and they are never taken over as abandoned.
              Production and queues keep running, but you can't send attacks or support yourself. It can't be turned on
              while attacks are on the way to you.
            </td>
          </tr>
          <tr>
            <td>{since ? <>Vacation mode is <b>on</b> since {new Date(since).toLocaleString()}.</> : <>Vacation mode is <b>off</b>.</>}</td>
          </tr>
          <tr>
            <td><input className="btn" type="submit" value={since ? "Turn off" : "Turn on"} /></td>
          </tr>
        </tbody>
      </table>
    </form>
  );
}

function DeleteForm({ onDeleted }) {
  const [password, setPassword] = useState("");
  const [submit, boxes] = useSubmit(async () => {
    if (!window.confirm("Do you really want to delete your account? This cannot be undone.")) return null;
    await api.deleteAccount(password);
    onDeleted?.();
    return null;
  });
  return (
    <form onSubmit={submit}>
      {boxes}
      <table className="vis">
        <tbody>
          <tr>
            <th colSpan="2">Delete account</th>
          </tr>
          <tr>
            <td colSpan="2">
              Your account is deleted in every world. Your villages stay on the map as barbarian villages; you leave your
              tribes, and your mail, reports and friends are removed.
            </td>
          </tr>
          <tr>
            <td>Password:</td>
            <td><input type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} /></td>
          </tr>
          <tr>
            <td />
            <td><input className="btn" type="submit" value="Delete account" /></td>
          </tr>
        </tbody>
      </table>
    </form>
  );
}

export function SettingsScreen({ mode, go, onPasswordChanged, onDeleted }) {
  const known = MODES.some(([m]) => m === mode);
  const current = known ? mode : "profile";
  // the menu lists more of the original's settings pages than this game has
  const unavailable = mode && !known;
  return (
    <>
      <h2>Settings</h2>
      <table width="100%">
        <tbody>
          <tr>
            <td valign="top" width="130px">
              <ModeMenu modes={MODES} current={unavailable ? mode : current} go={go} screen="settings" />
            </td>
            <td valign="top">
              {mode === "ticket" ? (
                <div className="info_box">
                  Found a bug or have an idea? Report it on{" "}
                  <a href={ISSUES_URL} target="_blank" rel="noreferrer">GitHub</a>.
                </div>
              ) : unavailable ? (
                <div className="error_box">This page is not available in this game.</div>
              ) : current === "profile" ? (
                <ProfileForm go={go} />
              ) : current === "block" ? (
                <BlockedSenders go={go} />
              ) : current === "settings" ? (
                <PrefsForm />
              ) : current === "change_passwd" ? (
                <PasswordForm onChanged={onPasswordChanged} />
              ) : current === "quickbar" ? (
                <QuickbarForm />
              ) : current === "vacation" ? (
                <VacationForm />
              ) : (
                <DeleteForm onDeleted={onDeleted} />
              )}
            </td>
          </tr>
        </tbody>
      </table>
    </>
  );
}
