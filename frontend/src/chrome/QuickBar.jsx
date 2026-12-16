import { hashOf } from "../lib/nav";
import { useQuickbar } from "../lib/quickbar";

// layouts/game.php: only drawn when the player has entries (settings:quickbar).
export function QuickBar({ go }) {
  const items = useQuickbar();
  const item = (screen, icon, label, key) => (
    <li key={key}>
      <span>
        <a href={hashOf(screen)} onClick={(e) => go(e, screen)}>
          {icon && <img src={`/graphic/buildings/${icon}.png`} className="middle" alt="" />} {label}
        </a>
      </span>
    </li>
  );
  if (!items.length) return null;
  return (
    <table id="quickbar_outer" align="center" width="100%" cellSpacing="0">
      <tbody>
        <tr>
          <td>
            <table id="quickbar_inner" style={{ borderCollapse: "collapse" }} width="100%">
              <tbody>
                <tr className="topborder"><td className="left" /><td className="main" /><td className="right" /></tr>
                <tr>
                  <td className="left" />
                  <td className="main">
                    <ul className="menu quickbar">
                      {items.map((q, i) => item(q.screen, q.icon, q.name, i))}
                    </ul>
                  </td>
                  <td className="right" />
                </tr>
                <tr className="bottomborder"><td className="left" /><td className="main" /><td className="right" /></tr>
                <tr>
                  <td className="shadow" colSpan="3">
                    <div className="leftshadow" />
                    <div className="rightshadow" />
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
