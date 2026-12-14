# Changelog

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
