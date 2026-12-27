import { useEffect, useState } from "react";
import { api } from "../../api";

// Image requests need the same bearer token and world header as other tribe requests.
export function TribeLogoImage({ id, revision, name }) {
  const [loaded, setLoaded] = useState(null);
  useEffect(() => {
    if (!revision) return;
    const controller = new AbortController();
    let url;
    api.tribeLogo(id, controller.signal).then((blob) => {
      if (controller.signal.aborted) return;
      url = URL.createObjectURL(blob);
      setLoaded({ id, revision, url });
    }).catch(() => {
      if (!controller.signal.aborted) setLoaded({ id, revision, error: true });
    });
    return () => {
      controller.abort();
      if (url) URL.revokeObjectURL(url);
    };
  }, [id, revision]);

  if (!revision || loaded?.revision !== revision || loaded?.id !== id) return null;
  if (loaded.error) return <small>Logo could not be loaded.</small>;
  return <img src={loaded.url} alt={name + " — tribe logo"} style={{ display: "block", width: "auto", height: "auto", maxWidth: "100%", maxHeight: 200 }} />;
}
