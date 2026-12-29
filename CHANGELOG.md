# Changelog

## 2026-12-29
- Players can upload, replace or remove a profile picture shared across all worlds in Settings > Profile.

## 2026-12-28
- Tribe founders and leaders can upload a coat of arms to display on the tribe profile.

## 2026-12-21
- Tribes that allow applications can now be joined by applying from a tribe's profile; applicants can withdraw, and members with invite rights accept or reject them on the Recruitment page.
- Computer players now apply to tribes with room, and NPC-led tribes answer applications and can require a configurable share of their weaker members' points.
- New world settings: NPC tribe applications, NPC tribe point requirement, and point requirement (%).

## 2026-12-17
- More screenshots in the README.

## 2026-12-16
- The first world of a new install is called World 1 (was Welt 1).
New installs start with two worlds (Welt 1 and Speed 1) instead of five.
New start option --twlan.grant-admin=<name> makes a player admin; the save file's location is printed at startup.
Login works behind an HTTPS reverse proxy, and the database console is off unless started with the twlan script.
- The README uses the new name too.
- The game is now called Tribal Wars Lan.
- New world setting caps how developed newly joining computer players are.
- Automatic backups run once a day and can be turned off with the start option --game.auto-backup-keep=0.
- Automatic daily backups (the last 7 are kept), a Docker health check, capped Docker logs, and the frontend lint runs in CI.
- Removed two unused computer-player intel fields.
- Changing a world's speed now also speeds up (or slows down) builds, recruiting and marches already under way.
- Computer players now train a paladin and skilled ones aim their catapults.
- Settings: edit your quick bar; it shows above the village header once it has entries.
- Map: make noble claims on villages; your tribe sees them on the map and in the popup.
- Overviews: the Villages per page setting now pages the list.
- Reports: rename them, sort them into folders, publish a link, forward them to other players, and search on the Filter tab.
- Fewer achievement popups at once, Beloved Friend can be earned, merchants can be called back within 5 minutes, conquered villages get a rally point.
- Small fixes: clearer errors on bad requests, warehouse cap in the village editor, no duplicate forum names, passwords need 8 characters, cleaner world/account deletion.
- Admin panel: open a new round of a world with the same settings.
- Opponents defeated rankings can be split into attacker, defender and supporter, and supporters now get their share of the kills.
- Admin panel: troop movements per world (turn back or bring home), ban accounts, and a log of admin changes.
- Mass recruitment and mass decommissioning: order units in all your villages from one page.
- New worlds start with NPC players right away (world setting "NPCs at the start", default 20).
- Reports: pages, and which reports you have read now follows you to other devices.
- Settings pages that don't exist here now say so, and Support links to the GitHub issues.
- Old battle reports no longer show a village's later owner as the defender.
- Logins: repeated wrong passwords make you wait, logins end after 30 days unused, and the admin can close registration.
- Lost password: the login page explains how to get a new one, and an admin can reset their own with a start option.
- Village overviews can be sorted by clicking the column headers.
- Map: "Send resources" opens the market with that village already filled in.
- Fast worlds can recruit more than one unit per second.
- Beginner protection now starts when you join a world, not when your account was made. Ended worlds no longer take new players.
- Docker: backups are now kept on the data volume, so they survive an update.
- Admin panel: download backups, and restore one (applied at the next server start, after saving the current state).
- Added an inventory and a daily login bonus. Chests drop resource packages and village boosts.
- Vacation mode in the settings: while it is on nobody can attack you, and your villages are never taken as abandoned.
- Players no longer lose their villages as abandoned because the server was switched off for a while.
- Admin panel: new Health page with tick times, memory and recent server warnings and errors.

## 2026-12-15
- Pending friend requests now show as a count next to Profile and Friends in the menu.
- Computer players no longer stop scouting you again right after a scouting pause ends.

## 2026-12-14
- Admin panel: mail all players of a world, and view or clean up a player's reports, mail and achievements.
- The game no longer freezes for minutes when started after a long break.
- New `twlan backup` command saves a safe copy of the game.
- New pages: Friends, Settings, Change password and Delete account.
- Corrected the bonus villages help text in the world settings.
- Cancelling a build order after catapults damaged the building refunds the full price again.
- Map groups accept village coordinates of 1000 and above.
- New world setting caps the skill of newly created NPCs.

## 2026-12-02
- Removed declaring war on and making peace with NPCs: how NPCs feel about you is hidden now and only shows in their scouts and attacks.
- New NPCs' personalities follow the world's difficulty (harder worlds get more raiders and conquerors); the admin NPC page shows whom each NPC is hostile toward.
- NPCs pick their fights by hostility: they keep an eye on rivals, raid enemies, take villages only from those they hate most, and hit back right after a failed attack. They no longer raid other NPCs at random.
- Territorial NPCs grow hostile toward close neighbours, tribes marked Enemy provoke each other, and NPC tribes mark players' tribes Enemy when they hate them.
- NPCs now hold a hidden hostility toward whoever hits them; their personality decides how angry, or how scared, a battle makes them.
- NPCs hold a grudge much longer (it halves every week instead of every 12 hours), adjustable per world.
- Peace with an NPC is only possible once your attacks on it have landed or been called off.
- Attacking an NPC of your own tribe gets you a warning, then kicked; NPCs you are at war with fight back even under a pact.
- Only the admin can open new worlds.
- Attacking your own villages no longer earns achievements.
- NPCs no longer pay more on the market than they get, and pay from their own stock.

## 2026-12-01
- Screenshots in the README.
- Version tags now create a GitHub release.
- GitHub Actions builds and publishes a Docker image.

## 2026-11-30
- NPC villages you renamed in the admin panel keep their name after a conquest.
- Fixed some lag: API responses no longer wait for the game lock.
- Tests use an in-memory database, so they can't touch the real save anymore.
- Merged a batch of fixes from the EmboxCopilotAccount fork.
- Maps can be bigger than 1000x1000 now.
- README has contribution guidelines.

## 2026-11-26
- Less lag from the NPC market and stats snapshots.
- Switching villages quickly no longer jumps back to the one you left.
