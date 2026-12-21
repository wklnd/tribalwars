/* templates ally/invite.php (menu name "Recruitment"): pending invitations and the invite form. */
import { Fragment, useState } from "react";
import { api } from "../../api";
import { PlayerLink, eventDate, thousands } from "./common";

export function Invite({ state, run, go }) {
  const [name, setName] = useState("");
  return (
    <div id="ally_content">
      <table width="100%">
        <tbody>
          <tr>
            <td width="45%" valign="top">
              {state.tribe.allowApply || state.applications.length > 0 ? (
                <>
                  <table width="400" className="vis">
                    <tbody>
                      <tr>
                        <th colSpan="4">Applications</th>
                      </tr>
                      {state.applications.length === 0 && (
                        <tr>
                          <td colSpan="4">No open applications.</td>
                        </tr>
                      )}
                      {state.applications.map((a) => {
                        const [day, time] = eventDate(a.at);
                        return (
                          <Fragment key={a.id}>
                            <tr>
                              <td><PlayerLink name={a.player} go={go} /></td>
                              <td>{thousands(a.points)} points</td>
                              <td>{day} {time}</td>
                              <td>
                                <a className="btn" href="#" onClick={(e) => { e.preventDefault(); run(() => api.tribeAcceptApplication(a.id)); }}>Accept</a>{" "}
                                <a className="btn" href="#" onClick={(e) => { e.preventDefault(); run(() => api.tribeRejectApplication(a.id)); }}>Reject</a>
                              </td>
                            </tr>
                            {a.text && (
                              <tr>
                                <td colSpan="4" style={{ whiteSpace: "pre-wrap" }}>{a.text}</td>
                              </tr>
                            )}
                          </Fragment>
                        );
                      })}
                    </tbody>
                  </table>
                  <br />
                </>
              ) : null}
              <table width="400" className="vis">
                <tbody>
                  <tr>
                    <th colSpan="3">Invitations</th>
                  </tr>
                  {state.invitations.map((i) => {
                    const [day, time] = eventDate(i.at);
                    return (
                      <tr key={i.id}>
                        <td><PlayerLink name={i.player} go={go} /></td>
                        <td>{day} {time}</td>
                        <td>
                          <a className="btn" href="#" onClick={(e) => { e.preventDefault(); run(() => api.tribeWithdraw(i.playerId)); }}>Withdraw</a>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>{" "}
              <br />
              <form method="post" onSubmit={(e) => { e.preventDefault(); run(() => api.tribeInvite(name)).then((ok) => ok && setName("")); }}>
                <table width="400" className="vis">
                  <tbody>
                    <tr>
                      <th colSpan="3">Invite</th>
                    </tr>
                    <tr>
                      <td>Name:</td>
                      <td><input type="text" value={name} name="name" className="input-text" onChange={(e) => setName(e.target.value)} /></td>
                      <td><input className="btn" type="submit" value="OK" /></td>
                    </tr>
                  </tbody>
                </table>
              </form>
            </td>
            <td width="55%" valign="top" />
          </tr>
        </tbody>
      </table>
    </div>
  );
}
