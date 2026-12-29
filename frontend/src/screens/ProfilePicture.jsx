import { useEffect, useRef, useState } from "react";
import { api } from "../api";

export function ProfilePicture({ name, version }) {
  const [url, setUrl] = useState(null);
  useEffect(() => {
    const controller = new AbortController();
    let objectUrl;
    api.profilePicture(name, controller.signal).then(blob => {
      if (controller.signal.aborted) return;
      objectUrl = URL.createObjectURL(blob);
      setUrl(objectUrl);
    }).catch(() => { if (!controller.signal.aborted) setUrl(null); });
    return () => {
      controller.abort();
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [name, version]);
  if (!url) return null;
  return <img alt="Profile picture" src={url} style={{ maxWidth:"100%", height:"auto" }} />;
}

async function validate(file) {
  if (!file || !file.size) throw new Error("Choose a picture first.");
  if (file.size > 256 * 1024) throw new Error("Choose an image no larger than 256 KiB.");
  const bytes = new Uint8Array(await file.slice(0, 10).arrayBuffer());
  const gif = bytes[0] === 71 && bytes[1] === 73 && bytes[2] === 70;
  if (!gif && !(bytes[0] === 137 && bytes[1] === 80) && !(bytes[0] === 255 && bytes[1] === 216)) {
    throw new Error("Only PNG, JPEG and GIF images are supported.");
  }
  const image = new Image();
  image.src = URL.createObjectURL(file);
  try {
    await image.decode();
  } catch {
    throw new Error("The image is invalid or damaged.");
  } finally { URL.revokeObjectURL(image.src); }
  if (image.naturalWidth > 270 || image.naturalHeight > 180) {
    throw new Error("The profile picture must be at most 270 x 180 pixels.");
  }
}

export function PictureEditor({ initialVersion }) {
  const [version, setVersion] = useState(initialVersion);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [status, setStatus] = useState("");
  const input = useRef(null);

  async function change(remove) {
    if (busy || (remove && !window.confirm("Remove your profile picture from all worlds?"))) return;
    setBusy(true);
    setError("");
    setStatus("");
    try {
      const file = input.current.files[0];
      if (!remove) await validate(file);
      const result = await (remove ? api.removeProfilePicture() : api.uploadProfilePicture(file));
      setVersion(result.pictureVersion);
      if (input.current) input.current.value = "";
      setStatus(remove ? "Profile picture removed." : "Profile picture saved.");
    } catch (e) {
      setError(e.status === 413 ? "Choose an image no larger than 256 KiB." : e.message);
    } finally { setBusy(false); }
  }

  return <tr>
    <td width="130" valign="top"><label htmlFor="profile-picture">Profile picture:</label></td>
    <td>
      {version && <div><ProfilePicture key={version} name="me" version={version} /></div>}
      <input ref={input} id="profile-picture" type="file" accept="image/png,image/jpeg,image/gif" disabled={busy}
        onChange={() => { setError(""); setStatus(""); }} />
      <div><small>PNG, JPEG or GIF; max. 270 &times; 180 px and 256 KiB. GIFs use the first frame.</small></div>
      <button className="btn" type="button" disabled={busy} onClick={() => change(false)}>Upload</button>{" "}
      {version && <button className="btn" type="button" disabled={busy} onClick={() => change(true)}>Remove picture</button>}
      {error && <div role="alert" className="error_box">{error}</div>}
      {status && <div role="status" className="success_box">{status}</div>}
    </td>
  </tr>;
}
