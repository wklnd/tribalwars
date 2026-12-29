import { takeVillageParam } from "./lib/nav";

const BASE = "/api";
const WORLD_KEY = "twlan_world";

// which world this browser plays in (sent with every request as X-World-Id)
export function getStoredWorld() {
  try {
    const v = window.localStorage.getItem(WORLD_KEY);
    return v ? Number(v) : null;
  } catch {
    return null;
  }
}

// login token: kept in localStorage ("Stay logged in") or sessionStorage (this tab only)
const TOKEN_KEY = "twlan_token";

export function getToken() {
  try {
    return window.localStorage.getItem(TOKEN_KEY) || window.sessionStorage.getItem(TOKEN_KEY) || null;
  } catch {
    return null;
  }
}

export function setToken(token, remember = true) {
  try {
    window.localStorage.removeItem(TOKEN_KEY);
    window.sessionStorage.removeItem(TOKEN_KEY);
    if (token) (remember ? window.localStorage : window.sessionStorage).setItem(TOKEN_KEY, token);
  } catch {
    /* storage unavailable */
  }
}

let worldId = getStoredWorld();

export function setWorldId(id) {
  worldId = id ?? null;
  loadVillageId();
  try {
    if (id == null) window.localStorage.removeItem(WORLD_KEY);
    else window.localStorage.setItem(WORLD_KEY, String(id));
  } catch {
    /* storage unavailable: the choice just isn't remembered */
  }
}

// which of the account's villages is played (sent as X-Village-Id; per world, forgotten when it is not one's own any more)
const villageKey = () => "twlan_village_" + (worldId ?? "x");
let villageId = null;
function loadVillageId() {
  try {
    const v = window.localStorage.getItem(villageKey());
    villageId = v ? Number(v) : null;
  } catch {
    villageId = null;
  }
}
loadVillageId();
// a link opened in a new tab (`?village=<id>#screen`) plays that village; the backend ignores it if it isn't one's own
{
  const fromLink = takeVillageParam();
  if (fromLink) setVillageId(fromLink);
}

export function getVillageId() {
  return villageId;
}

export function setVillageId(id) {
  villageId = id ?? null;
  try {
    if (id == null) window.localStorage.removeItem(villageKey());
    else window.localStorage.setItem(villageKey(), String(id));
  } catch {
    /* storage unavailable: the choice just isn't remembered */
  }
}

const requestHeaders = () => ({
  "Content-Type": "application/json",
  ...(worldId != null ? { "X-World-Id": String(worldId) } : {}),
  ...(villageId != null ? { "X-Village-Id": String(villageId) } : {}),
  ...(getToken() ? { Authorization: "Bearer " + getToken() } : {}),
});

// a long-lived response the caller reads chunk by chunk (the live-update stream): same headers as every request
export function openStream(path, signal) {
  return fetch(BASE + path, { headers: requestHeaders(), signal });
}

async function request(path, options) {
  const res = await fetch(BASE + path, {
    headers: requestHeaders(),
    ...options,
  });
  if (!res.ok) {
    const body = await res.json().catch(() => ({}));
    const err = new Error(body.error || `Request failed: ${res.status}`);
    err.status = res.status;
    throw err;
  }
  return res.json();
}

export const api = {
  register: (username, password) => request("/auth/register", { method: "POST", body: JSON.stringify({ username, password }) }),
  login: (username, password) => request("/auth/login", { method: "POST", body: JSON.stringify({ username, password }) }),
  logout: () => request("/auth/logout", { method: "POST" }).catch(() => {}),
  me: () => request("/auth/me"),
  changePassword: (current, password) => request("/account/password", { method: "PUT", body: JSON.stringify({ current, password }) }),
  deleteAccount: (current) => request("/account/delete", { method: "POST", body: JSON.stringify({ current }) }),
  vacation: () => request("/account/vacation"),
  setVacation: (on) => request("/account/vacation", { method: "PUT", body: JSON.stringify({ on }) }),
  prefs: () => request("/account/prefs"),
  savePrefs: (prefs) => request("/account/prefs", { method: "PUT", body: JSON.stringify({ prefs }) }),
  friends: () => request("/friends"),
  addFriend: (name) => request("/friends", { method: "POST", body: JSON.stringify({ name }) }),
  acceptFriend: (id) => request("/friends/" + id + "/accept", { method: "POST" }),
  removeFriend: (id) => request("/friends/" + id, { method: "DELETE" }),
  joinWorld: (id) => request("/worlds/" + id + "/join", { method: "POST" }),
  getWorlds: () => request("/worlds"),
  getVillage: () => request("/village"),
  getVillages: () => request("/villages"),
  getVillageOverview: () => request("/overview/villages"),
  getReports: () => request("/reports"),
  deleteReports: (ids) => request("/reports/delete", { method: "POST", body: JSON.stringify({ ids }) }),
  reportState: () => request("/reports/state"),
  markReportsRead: (ids) => request("/reports/read", { method: "POST", body: JSON.stringify({ ids }) }),
  renameReport: (id, title) => request("/reports/" + id + "/title", { method: "PUT", body: JSON.stringify({ title }) }),
  createReportFolder: (name) => request("/reports/folders", { method: "POST", body: JSON.stringify({ name }) }),
  deleteReportFolder: (id) => request("/reports/folders/" + id, { method: "DELETE" }),
  moveReports: (ids, folderId) => request("/reports/move", { method: "POST", body: JSON.stringify({ ids, folderId }) }),
  publishReports: (ids, publish) => request("/reports/publish", { method: "POST", body: JSON.stringify({ ids, publish }) }),
  forwardReports: (ids, to) => request("/reports/forward", { method: "POST", body: JSON.stringify({ ids, to }) }),
  claims: () => request("/claims"),
  claim: (villageId) => request("/claims/" + villageId, { method: "POST" }),
  unclaim: (villageId) => request("/claims/" + villageId, { method: "DELETE" }),
  publicReport: (token) => request("/reports/public/" + encodeURIComponent(token)),
  markReportsSeen: (id) => request("/reports/seen", { method: "POST", body: JSON.stringify({ id }) }),
  renameVillage: (name) => request("/village/name", { method: "PUT", body: JSON.stringify({ name }) }),
  build: (type) => request("/village/build", { method: "POST", body: JSON.stringify({ type }) }),
  demolish: (type) => request("/village/demolish", { method: "POST", body: JSON.stringify({ type }) }),
  finishBuild: (id) => request("/village/build/" + id + "/finish", { method: "POST" }),
  research: (type) => request("/village/research", { method: "POST", body: JSON.stringify({ type }) }),
  cancelResearch: (id) => request("/village/research/" + id, { method: "DELETE" }),
  mintCoin: (count = 1, villageId = null) => request("/village/coin", { method: "POST", body: JSON.stringify({ count, villageId }) }),
  cancelBuild: (id) => request("/village/build/" + id, { method: "DELETE" }),
  moveBuild: (id, position) => request("/village/build/" + id + "/move", { method: "POST", body: JSON.stringify({ position }) }),
  train: (type, count) => request("/village/train", { method: "POST", body: JSON.stringify({ type, count }) }),
  decommission: (type, count) => request("/village/decommission", { method: "POST", body: JSON.stringify({ type, count }) }),
  // mass recruitment: the same order in another own village than the one being played
  trainIn: (villageId, type, count, decommission = false) =>
    request(decommission ? "/village/decommission" : "/village/train", {
      method: "POST",
      headers: { ...requestHeaders(), "X-Village-Id": String(villageId) },
      body: JSON.stringify({ type, count }),
    }),
  player: (name) => request("/players/" + encodeURIComponent(name)),
  playerStats: (name, range) => request("/players/" + encodeURIComponent(name) + "/stats?range=" + range),
  profilePicture: async (name, signal) => {
    const res = await fetch(BASE + "/players/" + encodeURIComponent(name) + "/picture",
      { headers: requestHeaders(), signal, cache: "no-store" });
    if (!res.ok) throw new Error("Could not load the profile picture.");
    return res.blob();
  },
  uploadProfilePicture: file => {
    const body = new FormData();
    body.append("image", file);
    const headers = requestHeaders();
    delete headers["Content-Type"];
    return request("/profile/picture", { method:"POST", headers, body });
  },
  removeProfilePicture: () => request("/profile/picture", { method:"DELETE" }),
  editProfile: (body) => request("/profile", { method: "PUT", body: JSON.stringify(body) }),
  achievements: () => request("/achievements"),
  unseenAchievements: () => request("/achievements/unseen", { method: "POST" }),
  achievementRanking: () => request("/achievements/ranking"),
  cancelTrain: (id) => request("/village/train/" + id, { method: "DELETE" }),
  moveTrain: (id, position) => request("/village/train/" + id + "/move", { method: "POST", body: JSON.stringify({ position }) }),
  renamePaladin: (name) => request("/village/paladin-name", { method: "PUT", body: JSON.stringify({ name }) }),
  support: (targetVillageId, units, label) =>
    request("/village/support", { method: "POST", body: JSON.stringify({ targetVillageId, units, label }) }),
  withdrawSupport: (armyId, units) =>
    request("/village/support/withdraw", { method: "POST", body: JSON.stringify({ armyId, units }) }),
  renameCommand: (movementId, incoming, label) =>
    request("/village/command/rename", { method: "POST", body: JSON.stringify({ movementId, incoming, label }) }),
  cancelCommand: (movementId) => request("/village/command/cancel", { method: "POST", body: JSON.stringify({ movementId }) }),
  sendBackSupport: (armyId) => request("/village/support/sendback", { method: "POST", body: JSON.stringify({ armyId }) }),
  // catapultTarget: backend BuildingType the catapults aim at (undefined = random)
  attack: (targetVillageId, units, catapultTarget, label) =>
    request("/village/attack", { method: "POST", body: JSON.stringify({ targetVillageId, units, catapultTarget, label }) }),

  // ---- tribes (every action answers with the viewer's fresh tribe state)
  farm: () => request("/farm"),
  saveFarm: (config) => request("/farm", { method: "PUT", body: JSON.stringify({ config }) }),
  tribes: () => request("/tribes"),
  rankingPlayers: (sort = "points", continent) =>
    request("/ranking/players?sort=" + sort + (continent != null ? "&continent=" + continent : "")),
  rankingTribes: (sort = "points", continent) =>
    request("/ranking/tribes?sort=" + sort + (continent != null ? "&continent=" + continent : "")),
  tribeProfile: (id) => request("/tribes/" + id),
  tribeMap: () => request("/tribe/map"),
  tribe: (start = 0) => request("/tribe?start=" + start),
  foundTribe: (name, tag) => request("/tribe", { method: "POST", body: JSON.stringify({ name, tag }) }),
  tribeInvite: (name) => request("/tribe/invite", { method: "POST", body: JSON.stringify({ name }) }),
  tribeWithdraw: (playerId) => request("/tribe/invite/withdraw", { method: "POST", body: JSON.stringify({ playerId }) }),
  tribeAccept: (id) => request("/tribe/invitations/" + id + "/accept", { method: "POST" }),
  tribeReject: (id) => request("/tribe/invitations/" + id + "/reject", { method: "POST" }),
  tribeApply: (id, text) => request("/tribes/" + id + "/apply", { method: "POST", body: JSON.stringify({ text }) }),
  tribeWithdrawApplication: (id) => request("/tribes/" + id + "/apply/withdraw", { method: "POST" }),
  tribeAcceptApplication: (id) => request("/tribe/applications/" + id + "/accept", { method: "POST" }),
  tribeRejectApplication: (id) => request("/tribe/applications/" + id + "/reject", { method: "POST" }),
  tribeLeave: () => request("/tribe/leave", { method: "POST" }),
  tribeKick: (playerId) => request("/tribe/kick", { method: "POST", body: JSON.stringify({ playerId }) }),
  tribeRights: (playerId, roles, title, titleOutside) =>
    request("/tribe/members/" + playerId + "/rights", { method: "PUT", body: JSON.stringify({ roles, title, titleOutside }) }),
  tribeProperties: (body) => request("/tribe/properties", { method: "PUT", body: JSON.stringify(body) }),
  tribeRecruitment: (allowApply, template) => request("/tribe/recruitment", { method: "PUT", body: JSON.stringify({ allowApply, template }) }),
  tribeDescription: (text) => request("/tribe/description", { method: "PUT", body: JSON.stringify({ text }) }),
  uploadTribeLogo: (file) => {
    const body = new FormData();
    body.append("image", file);
    const headers = requestHeaders();
    delete headers["Content-Type"]; // fetch supplies the multipart boundary.
    return request("/tribe/logo", { method: "POST", headers, body }).catch((err) => {
      if (err.status === 413) err.message = "The logo must be no larger than 256 KiB.";
      throw err;
    });
  },
  removeTribeLogo: () => request("/tribe/logo", { method: "DELETE" }),
  tribeLogo: async (id, signal) => {
    const res = await fetch(BASE + "/tribes/" + encodeURIComponent(id) + "/logo", {
      headers: requestHeaders(), signal, cache: "no-store",
    });
    if (!res.ok) throw new Error("Could not load the tribe logo.");
    return res.blob();
  },
  tribeAnnouncement: (text) => request("/tribe/announcement", { method: "PUT", body: JSON.stringify({ text }) }),
  tribeAddRelation: (tag, kind) => request("/tribe/relations", { method: "POST", body: JSON.stringify({ tag, kind }) }),
  tribeEndRelation: (tribeId) => request("/tribe/relations/" + tribeId, { method: "DELETE" }),
  tribeDisband: () => request("/tribe/disband", { method: "POST" }),

  market: () => request("/market"),
  marketSend: (targetVillageId, wood, clay, iron) => request("/market/send", { method: "POST", body: JSON.stringify({ targetVillageId, wood, clay, iron }) }),
  marketCreateOffer: (offer) => request("/market/offers", { method: "POST", body: JSON.stringify(offer) }),
  marketRecall: (id) => request("/market/transports/" + id + "/recall", { method: "POST" }),
  marketCancelOffer: (id) => request("/market/offers/" + id, { method: "DELETE" }),
  marketAccept: (id, times) => request("/market/offers/" + id + "/accept", { method: "POST", body: JSON.stringify({ times }) }),

  groups: () => request("/groups"),
  createGroup: (name) => request("/groups", { method: "POST", body: JSON.stringify({ name }) }),
  renameGroup: (id, name) => request("/groups/" + id, { method: "PUT", body: JSON.stringify({ name }) }),
  deleteGroup: (id) => request("/groups/" + id, { method: "DELETE" }),
  assignGroups: (villageId, groupIds) => request("/groups/village/" + villageId, { method: "PUT", body: JSON.stringify({ groupIds }) }),
  villageNote: () => request("/village/note"),
  saveVillageNote: (text) => request("/village/note", { method: "PUT", body: JSON.stringify({ text }) }),
  // map groups (#119): coloured players / tribes / villages on the map
  mapGroups: () => request("/map/groups"),
  createMapGroup: (name, color) => request("/map/groups", { method: "POST", body: JSON.stringify({ name, color }) }),
  updateMapGroup: (id, changes) => request("/map/groups/" + id, { method: "PUT", body: JSON.stringify(changes) }),
  deleteMapGroup: (id) => request("/map/groups/" + id, { method: "DELETE" }),
  addMapGroupEntry: (id, kind, query) => request("/map/groups/" + id + "/entries", { method: "POST", body: JSON.stringify({ kind, query }) }),
  removeMapGroupEntry: (id, entryId) => request("/map/groups/" + id + "/entries/" + entryId, { method: "DELETE" }),

  tribeWars: (own = false) => request("/tribes/wars" + (own ? "?own=true" : "")),

  // ---- tribe forum
  forum: () => request("/tribe/forum"),
  forumUnread: () => request("/tribe/forum/unread"),
  forumMarkRead: (boardId) => request("/tribe/forum/read" + (boardId ? "?boardId=" + boardId : ""), { method: "POST" }),
  forumBoard: (id, page = 0) => request("/tribe/forum/boards/" + id + "?page=" + page),
  forumCreateBoard: (name, kind) => request("/tribe/forum/boards", { method: "POST", body: JSON.stringify({ name, kind }) }),
  forumEditBoard: (id, name, kind) => request("/tribe/forum/boards/" + id, { method: "PUT", body: JSON.stringify({ name, kind }) }),
  forumDeleteBoard: (id) => request("/tribe/forum/boards/" + id, { method: "DELETE" }),
  forumNewThread: (boardId, body) => request("/tribe/forum/boards/" + boardId + "/threads", { method: "POST", body: JSON.stringify(body) }),
  forumThread: (id, page = -1) => request("/tribe/forum/threads/" + id + "?page=" + page),
  forumReply: (id, body) => request("/tribe/forum/threads/" + id + "/posts", { method: "POST", body: JSON.stringify({ body }) }),
  forumModerate: (id, what) => request("/tribe/forum/threads/" + id + "/" + what, { method: "POST" }),
  forumMove: (id, boardId) => request("/tribe/forum/threads/" + id + "/move", { method: "POST", body: JSON.stringify({ boardId }) }),
  forumVote: (id, optionId) => request("/tribe/forum/threads/" + id + "/vote", { method: "POST", body: JSON.stringify({ optionId }) }),
  forumDeleteThread: (id) => request("/tribe/forum/threads/" + id, { method: "DELETE" }),
  forumEditPost: (id, body) => request("/tribe/forum/posts/" + id, { method: "PUT", body: JSON.stringify({ body }) }),
  forumDeletePost: (id) => request("/tribe/forum/posts/" + id, { method: "DELETE" }),

  // ---- inventory + daily bonus
  inventory: () => request("/inventory"),
  inventoryChanges: () => request("/inventory/changes"),
  inventorySeen: (code) => request("/inventory/seen", { method: "POST", body: JSON.stringify({ code }) }),
  inventoryUse: (code) => request("/inventory/use", { method: "POST", body: JSON.stringify({ code }) }),
  dailyBonus: () => request("/daily-bonus"),
  openChest: (day) => request("/daily-bonus/" + day, { method: "POST" }),

  // ---- mail
  mailInbox: (folder = 0, page = 0) => request("/mail?folder=" + folder + "&page=" + page),
  mailUnread: () => request("/mail/unread"),
  mailView: (id) => request("/mail/" + id),
  mailSend: (to, subject, body) => request("/mail", { method: "POST", body: JSON.stringify({ to, subject, body }) }),
  mailReply: (id, body) => request("/mail/" + id + "/reply", { method: "POST", body: JSON.stringify({ body }) }),
  mailDelete: (ids) => request("/mail/delete", { method: "POST", body: JSON.stringify({ ids }) }),
  mailRead: (ids, read = true) => request("/mail/read?read=" + read, { method: "POST", body: JSON.stringify({ ids }) }),
  mailMove: (ids, folderId) => request("/mail/move", { method: "POST", body: JSON.stringify({ ids, folderId }) }),
  mailCreateFolder: (name) => request("/mail/folders", { method: "POST", body: JSON.stringify({ name }) }),
  mailRenameFolder: (id, name) => request("/mail/folders/" + id, { method: "PUT", body: JSON.stringify({ name }) }),
  mailDeleteFolder: (id) => request("/mail/folders/" + id, { method: "DELETE" }),
  mailAddresses: () => request("/mail/contacts"),
  mailAddAddress: (name) => request("/mail/contacts", { method: "POST", body: JSON.stringify({ name }) }),
  mailRemoveAddress: (id) => request("/mail/contacts/" + id, { method: "DELETE" }),
  mailBlocked: () => request("/mail/blocked"),
  mailBlock: (name) => request("/mail/blocked", { method: "POST", body: JSON.stringify({ name }) }),
  mailUnblock: (id) => request("/mail/blocked/" + id, { method: "DELETE" }),
  mailCircular: () => request("/mail/circular"),
  mailSendCircular: (subject, body) => request("/mail/circular", { method: "POST", body: JSON.stringify({ subject, body }) }),
};

// ---- admin panel (/api/admin/*; needs an ADMIN account). Some endpoints answer 204 No Content, hence the own helper.
async function adminRequest(path, method = "GET", body) {
  const res = await fetch(BASE + "/admin" + path, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(getToken() ? { Authorization: "Bearer " + getToken() } : {}),
    },
    ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
  });
  const text = await res.text().catch(() => "");
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = null;
  }
  if (!res.ok) {
    const err = new Error((data && data.error) || `Request failed: ${res.status}`);
    err.status = res.status;
    throw err;
  }
  return data;
}

api.admin = {
  dashboard: () => adminRequest("/dashboard"),
  backup: () => adminRequest("/backup", "POST"),
  restoreBackup: (name) => adminRequest("/backups/" + encodeURIComponent(name) + "/restore", "POST"),
  cancelRestore: () => adminRequest("/backups/restore", "DELETE"),
  // a plain link can't send the login token, so fetch the file and hand it to the browser
  downloadBackup: async (name) => {
    const res = await fetch(BASE + "/admin/backups/" + encodeURIComponent(name), { headers: { Authorization: "Bearer " + getToken() } });
    if (!res.ok) throw new Error(`Download failed: ${res.status}`);
    const url = URL.createObjectURL(await res.blob());
    const a = Object.assign(document.createElement("a"), { href: url, download: name });
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
  },
  health: () => adminRequest("/health"),
  serverSettings: () => adminRequest("/server-settings"),
  saveServerSettings: (body) => adminRequest("/server-settings", "PUT", body),
  clearHealthLogs: () => adminRequest("/health/logs", "DELETE"),
  catalog: () => adminRequest("/catalog"),
  worlds: () => adminRequest("/worlds"),
  createWorld: (body) => adminRequest("/worlds", "POST", body),
  updateWorld: (id, body) => adminRequest("/worlds/" + id, "PUT", body),
  deleteWorld: (id) => adminRequest("/worlds/" + id, "DELETE"),
  compactWorld: (id) => adminRequest("/worlds/" + id + "/compact", "POST"),
  copyWorld: (id, name) => adminRequest("/worlds/" + id + "/copy", "POST", { name }),
  worldPlayers: (id) => adminRequest("/worlds/" + id + "/players"),
  removePlayer: (worldId, accountId, body) => adminRequest("/worlds/" + worldId + "/players/" + accountId + "/remove", "POST", body),
  worldNpcs: (worldId) => adminRequest("/worlds/" + worldId + "/npcs"),
  updateNpcProfile: (accountId, body) => adminRequest("/npcs/" + accountId + "/profile", "PUT", body),
  npcLog: (worldId, { kind, npc, limit } = {}) => adminRequest("/worlds/" + worldId + "/npc-log?limit=" + (limit ?? 100) + (kind ? "&kind=" + kind : "") + (npc ? "&npc=" + npc : "")),
  createNpcs: (worldId, body) => adminRequest("/worlds/" + worldId + "/npcs", "POST", body),
  worldVillages: (id) => adminRequest("/worlds/" + id + "/villages"),
  worldTribes: (id) => adminRequest("/worlds/" + id + "/tribes"),
  disbandTribe: (worldId, tribeId) => adminRequest("/worlds/" + worldId + "/tribes/" + tribeId + "/disband", "POST"),
  addTribeMember: (worldId, tribeId, accountId) => adminRequest("/worlds/" + worldId + "/tribes/" + tribeId + "/members", "POST", { accountId }),
  removeTribeMember: (worldId, accountId) => adminRequest("/worlds/" + worldId + "/tribes/members/" + accountId, "DELETE"),
  createBarbarians: (worldId, body) => adminRequest("/worlds/" + worldId + "/barbarians", "POST", body),
  village: (id) => adminRequest("/villages/" + id),
  updateVillage: (id, body) => adminRequest("/villages/" + id, "PUT", body),
  finishQueues: (id) => adminRequest("/villages/" + id + "/finish-queues", "POST"),
  deleteVillage: (id) => adminRequest("/villages/" + id, "DELETE"),
  accounts: () => adminRequest("/accounts"),
  setAdmin: (id, admin) => adminRequest("/accounts/" + id + "/admin", "POST", { admin }),
  setBanned: (id, banned) => adminRequest("/accounts/" + id + "/ban", "POST", { banned }),
  adminLog: () => adminRequest("/log"),
  movements: (worldId) => adminRequest("/worlds/" + worldId + "/movements"),
  recallMovement: (id) => adminRequest("/movements/" + id + "/recall", "POST"),
  setPassword: (id, password) => adminRequest("/accounts/" + id + "/password", "POST", { password }),
  deleteAccount: (id) => adminRequest("/accounts/" + id, "DELETE"),
  playerData: (worldId, accountId) => adminRequest("/worlds/" + worldId + "/players/" + accountId + "/data"),
  deletePlayerReports: (worldId, accountId, ids) => adminRequest("/worlds/" + worldId + "/players/" + accountId + "/reports/delete", "POST", { ids }),
  playerMail: (worldId, accountId, threadId) => adminRequest("/worlds/" + worldId + "/players/" + accountId + "/mail/" + threadId),
  deletePlayerMail: (worldId, accountId, threadId) => adminRequest("/worlds/" + worldId + "/players/" + accountId + "/mail/" + threadId, "DELETE"),
  setPlayerAchievement: (worldId, accountId, key, level) => adminRequest("/worlds/" + worldId + "/players/" + accountId + "/achievements/" + key, "PUT", { level }),
  mailAll: (worldId, body) => adminRequest("/worlds/" + worldId + "/mail", "POST", body),
  createRandomBarbarians: (worldId, body) => adminRequest("/worlds/" + worldId + "/barbarians/random", "POST", body),
  randomVillagePreview: (development) => adminRequest("/random-village-preview", "POST", { development }),
};
