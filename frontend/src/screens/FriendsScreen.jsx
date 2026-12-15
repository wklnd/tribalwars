// screen=buddies (profile > Friends): the original has only the menu entry, so this uses game.css classes only.
import { useEffect, useState } from "react";
import { api } from "../api";
import { hashOf } from "../lib/nav";

const ago = (iso) => {
  if (!iso) return "-";
  const min = Math.floor((Date.now() - new Date(iso).getTime()) / 60000);
  if (min < 5) return "online";
  if (min < 60) return min + " min ago";
  if (min < 48 * 60) return Math.floor(min / 60) + " h ago";
  return Math.floor(min / 1440) + " days ago";
};

export function FriendsScreen({ go, onChanged }) {
  const [list, setList] = useState(null);
  const [name, setName] = useState("");
  const [error, setError] = useState(null);

  useEffect(() => {
    api.friends().then(setList).catch((e) => setError(e.message));
  }, []);

  const run = (p) => {
    setError(null);
    return p.then((l) => { setList(l); onChanged?.(); }).catch((e) => setError(e.message));
  };
  const add = (e) => {
    e.preventDefault();
    run(api.addFriend(name)).then(() => setName(""));
  };
  const player = (n) => (
    <a href={hashOf("info_player:p_" + n)} onClick={(e) => go(e, "info_player:p_" + n)}>{n}</a>
  );
  const section = (status, title, extra) => {
    const rows = (list ?? []).filter((f) => f.status === status);
    if (!rows.length && status !== "friend") return null;
    return (
      <table className="vis" width="100%" style={{ marginBottom: 10 }}>
        <tbody>
          <tr>
            <th>{title}</th>
            {status === "friend" && <th width="120">Last active</th>}
            <th width="160" />
          </tr>
          {rows.map((f) => (
            <tr key={f.id}>
              <td>{player(f.name)}</td>
              {status === "friend" && <td>{ago(f.lastSeen)}</td>}
              <td>{extra(f)}</td>
            </tr>
          ))}
          {!rows.length && (
            <tr>
              <td colSpan="3">You have no friends yet.</td>
            </tr>
          )}
        </tbody>
      </table>
    );
  };
  const link = (label, fn) => (
    <a href="#" onClick={(e) => { e.preventDefault(); fn(); }}>{label}</a>
  );

  return (
    <>
      <h2>Friends</h2>
      {error && <div className="error_box">{error}</div>}
      {list == null ? (
        !error && <p>Loading…</p>
      ) : (
        <>
          {section("incoming", "Friend requests", (f) => (
            <>
              {link("Accept", () => run(api.acceptFriend(f.id)))} | {link("Decline", () => run(api.removeFriend(f.id)))}
            </>
          ))}
          {section("friend", "Friends", (f) => (
            <>
              <a href={hashOf("mail:new_" + f.name)} onClick={(e) => go(e, "mail:new_" + f.name)}>Send message</a> |{" "}
              {link("Remove", () => window.confirm("Remove " + f.name + " from your friends?") && run(api.removeFriend(f.id)))}
            </>
          ))}
          {section("outgoing", "Sent requests", (f) => link("Withdraw", () => run(api.removeFriend(f.id))))}
        </>
      )}
      <form onSubmit={add}>
        <table className="vis">
          <tbody>
            <tr>
              <th colSpan="2">Add friend</th>
            </tr>
            <tr>
              <td>Player name:</td>
              <td>
                <input type="text" maxLength="50" value={name} onChange={(e) => setName(e.target.value)} />{" "}
                <input className="btn" type="submit" value="Send request" />
              </td>
            </tr>
          </tbody>
        </table>
      </form>
    </>
  );
}
