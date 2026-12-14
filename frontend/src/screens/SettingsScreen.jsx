// screen=settings: Profile (text, location, birthday), Settings (account-wide options, lib/prefs.js), Change password,
// Delete account and Block player (blocked mail senders). The original has none of these pages, so they use game.css classes only.
import { useEffect, useState } from "react";
import { api } from "../api";
import { ModeMenu } from "../lib/ui";
import { BlockedSenders } from "./MailScreen";
import { hashOf } from "../lib/nav";
import { PREFS, getPref, setPref } from "../lib/prefs";

const MODES = [
  ["profile", "Profile"],
  ["settings", "Settings"],
  ["change_passwd", "Change password"],
  ["delete", "Delete account"],
  ["block", "Block player"],
];

function ProfileForm({ go }) {
  const [form, setForm] = useState(null);
  const [message, setMessage] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    api.player("me").then((p) => setForm({ description: p.description, location: p.location, birthday: p.birthday })).catch((e) => setError(e.message));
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
          <tr>
            <td width="130">Birthday:</td>
            <td><input type="date" value={form.birthday} onChange={set("birthday")} /></td>
          </tr>
          <tr>
            <td>Location:</td>
            <td><input type="text" maxLength="60" size="30" value={form.location} onChange={set("location")} /></td>
          </tr>
          <tr>
            <td valign="top">Profile text:</td>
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
  const current = MODES.some(([m]) => m === mode) ? mode : "profile";
  return (
    <>
      <h2>Settings</h2>
      <table width="100%">
        <tbody>
          <tr>
            <td valign="top" width="130px">
              <ModeMenu modes={MODES} current={current} go={go} screen="settings" />
            </td>
            <td valign="top">
              {current === "profile" ? (
                <ProfileForm go={go} />
              ) : current === "block" ? (
                <BlockedSenders go={go} />
              ) : current === "settings" ? (
                <PrefsForm />
              ) : current === "change_passwd" ? (
                <PasswordForm onChanged={onPasswordChanged} />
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
