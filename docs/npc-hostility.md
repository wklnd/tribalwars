# NPC hostility (replaces player wars and grudges)

Status: plan, for review. Branch `war/npc-warfare`.

## Goal

Wars between players and NPCs become a hidden attitude. Players only see diplomacy between tribes, as in the
original game. Every NPC has its own hidden **hostility** toward each other account (a player or an NPC). That
hostility rises through what happens in the world, falls over time, and the NPC's personality decides what it does
about it. A player can't see hostility anywhere: they find out when scouts or attacks show up.

## The model

One row per (NPC, target account) in a new table `npc_hostility`:
`worldId, npcAccountId, targetAccountId, score, updatedAt, lastPlannedAt`.

- `score` runs from 0 to 10. It decays with the existing world setting `npcGrudgeHalfLifeHours` (default 168 world hours).
- Thresholds (the same for everyone; the personality changes how fast the score rises and which stages an NPC uses):

| score | stage | the NPC... |
|---|---|---|
| < 1 | indifferent | leaves the target alone |
| 1 | **watch** | scouts the target now and then (stale intel, at most once per world day) |
| 3 | **raid** | attacks and farms the target |
| 6 | **conquer** | sends noblemen (if its archetype conquers and `npcConquest` allows it) |

- **Hidden:** no API returns hostility to players. The admin NPC page shows it (for debugging and balance).

## What raises hostility

The amounts are scaled by the NPC's traits (below). The numbers are starting values, to be tuned with `npc_sim.py`.

| event | to whom | amount |
|---|---|---|
| attack landed on one of its villages | the attacker | +1.5 (failed attack +0.7, conquest +5) |
| scouts landed on it | the scouting account | +0.3 |
| attack on a tribe-mate | the attacker, from loyal tribe-mates | `loyalty` × the above |
| proximity: an account's village within `territory` fields | that account | `territoriality` × a small amount per world hour, while close |
| its tribe has marked the target's tribe Enemy, or the target's tribe marked its tribe Enemy | members of that tribe | +0.5 per world day |
| it lost troops attacking the target | the target | −(losses relative to its army) × `caution`, so a beaten NPC backs off |
| a heavy defeat on its own village | the attacker | as above, for cautious NPCs (it becomes scared, not angrier) |

**"Beat it"** works through that last part: whether a defeat makes an NPC angrier or scared depends on `caution`.
A cautious NPC's hostility drops after it loses most of an army. A stubborn one's rises.

## Personalities (extend the archetypes)

The traits are 0–1 per archetype, with small random variation per NPC (from its account id, as today):

| archetype | territoriality (neighbours) | loyalty (tribe joins in) | caution (backs off when beaten) | retaliation (anger per hit) | stages it uses |
|---|---|---|---|---|---|
| FARMER | 0 (ignores) | 0.2 | 0.8 | 0.6 | watch, raid; mainly barbarians |
| RAIDER | 0.5 | 0.5 | 0.3 | 1.2 | all but conquer |
| TURTLE | 0 | 0.6 (support, not attacks) | 0.9 | 0.3 | defends; strikes only after repeated hits |
| CONQUEROR | 1.0 (expands) | 0.6 | 0.2 | 1.0 | all |
| TRADER | 0 | 0.3 | 0.9 | 0.4 | watch only, until attacked repeatedly |
| BALANCED | 0.3 | 0.5 | 0.5 | 0.8 | all |

- "Doesn't care about neighbours" = territoriality 0. "Scouts but stops there" = a low cap on hostility from
  proximity (it reaches *watch* but never *raid*). "Super aggressive, grabs territory" = CONQUEROR. "Just farms
  barbarians" = FARMER.
- A peaceful NPC that gets attacked defends itself (recruits defence, asks its tribe for support). It only crosses
  into *raid* after repeated hits, because its retaliation trait is low.
- Barbarian farming is unaffected: barbarian villages aren't accounts, and NPCs farm them as today.

## Tribes and diplomacy (visible)

- Tribe-mates join in **sometimes, by trait**: a hit on a member raises the hostility of every NPC member by `loyalty` × the amount.
- A player's tribe marking an NPC tribe **Enemy** provokes that tribe's NPCs (table above).
- An NPC tribe whose members are, on average, at *raid* level toward a player tribe marks it **Enemy** on its
  diplomacy page (visible), and removes the mark once they calm down.
- **NAP/Partner** stops proximity and the Enemy mark from raising hostility. Attacks still provoke, so a pact
  is no shield (the fix from commit e09757b stays).
- Attacking an NPC of your own tribe: warning, then kick (stays), plus hostility as usual once you're out.

## Beginner protection and revenge

- Protected players can attack anyone who isn't protected (unchanged). NPCs can't scout or attack them.
- Hostility toward a protected player **doesn't decay** while the protection runs. The NPC trains offence for
  the strike, and once the protection ends it scouts and strikes (within the caps below).

## Choosing the moment (difficulty above passive; better with skill)

- **Army away:** it strikes when its latest intel (spy level 4 or a battle) shows the target's troops are out.
- **Night:** if `warNoNightAttacks` is off, it prefers landing at night only when the night bonus doesn't hurt it
  (an empty garrison); otherwise night stays forbidden as now.
- **After your failed attack:** a counterattack within the next world hour, while your army is rebuilding.

## Caps (kept)

`warAttacksPerHour` and `warNoNightAttacks` keep limiting NPC attacks on real players (renamed in the UI to
"NPC attacks per hour" and "No NPC night attacks"; the keys stay so saved settings still apply).

## Difficulty = skill + mix

`npcDifficulty` keeps setting how well NPCs play (the existing presets). It also sets the **personality mix** of
NPCs created from then on:

| | FARMER | TRADER | TURTLE | BALANCED | RAIDER | CONQUEROR |
|---|---|---|---|---|---|---|
| passive | 35 % | 25 % | 25 % | 15 % | 0 | 0 |
| normal | 25 % | 15 % | 15 % | 25 % | 12 % | 8 % |
| hard | 15 % | 10 % | 10 % | 25 % | 22 % | 18 % |
| brutal | 10 % | 5 % | 5 % | 20 % | 30 % | 30 % |

Existing NPCs keep their archetype; the admin can still change it per NPC. (Possible later: re-roll the mix
when the difficulty changes.)

## Removed

- `player_war`, `PlayerWarService` (declare/peace, war on attack, the pending/cancel logic), the profile's
  "Declare war / Make peace" links and the war list, `warPeaceHours`, `npc_grudge` (folded into hostility).
- Migration: drop the `player_war` and `npc_grudge` rows (the save isn't important). Tables stay in the DB
  (ddl-auto never drops them); the code stops using them.
- NPC-vs-NPC fighting uses the same hostility system: the random "raid mood" on nearby NPCs goes away.
  Barbarian raids keep the mood.

## Implementation steps (one commit each)

1. `npc_hostility` table + `NpcHostility` service (raise/decay/read, protection freeze), unit tests for decay and thresholds.
2. Events: CombatService/MovementService feed attacks, scouts, losses, tribe-mate loyalty; drop grudge writes.
3. Proximity + diplomacy ticks (once per world hour per NPC, using `WorldView.near`); NPC tribes set/clear Enemy.
4. `NpcMilitary` targeting: stages replace war targets/grudge weights/NPC raid mood; revenge after protection; timing rules.
5. Personality traits per archetype + difficulty mix for new NPCs (`NpcProfiles`), admin NPC page shows traits + top hostilities.
6. Remove `PlayerWarService`, the war endpoints and the profile UI, `warPeaceHours`; update the setting descriptions, CLAUDE.md and the tests.
7. Balance run with `backend/tools/npc_sim.py` per difficulty; tune the numbers above.

## Open questions for review

- Hostility numbers and thresholds above: fine as starting points?
- Proximity range `territory`: 10 fields for RAIDER/BALANCED and 15 for CONQUEROR?
- Should NPCs taunt or announce at all? (Decided: no; only incoming attacks.)
