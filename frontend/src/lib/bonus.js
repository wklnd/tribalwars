/* Bonus villages. The code is the original's bonus id: game.css draws the small icon with `bonus_icon bonus_icon_<code>`
   (graphic/overview/bonus_icons.png; rendered order: axe, shovel, pickaxe, bread, swords, horseshoe, gears, resource pile, wheel) and the map
   popup shows graphic/bonus/<image>.png. The original computes the texts and effects in
   compiled code, so the texts and numbers here are the classic Tribal Wars ones (the backend's BonusType has the same table). */
export const BONUS = {
  1: { image: "wood", text: "+100% wood production", production: { wood: 2 } },
  2: { image: "stone", text: "+100% clay production", production: { stone: 2 } },
  3: { image: "iron", text: "+100% iron production", production: { iron: 2 } },
  4: { image: "farm", text: "+10% population", population: 1.1 },
  5: { image: "barracks", text: "Recruitment in the barracks is 33% faster", recruit: { building: "barracks", factor: 1 / 1.5 } },
  6: { image: "stable", text: "Recruitment in the stable is 33% faster", recruit: { building: "stable", factor: 1 / 1.5 } },
  7: { image: "garage", text: "Recruitment in the workshop is 50% faster", recruit: { building: "garage", factor: 0.5 } },
  8: { image: "all", text: "+30% production of all resources", production: { wood: 1.3, stone: 1.3, iron: 1.3 } },
  9: { image: "storage", text: "+50% storage capacity and merchants", capacity: 1.5 },
};

export const bonusOf = (code) => (code ? BONUS[code] ?? null : null);

/* Permanent inventory boosts of a village: bit (ItemType.bit on the backend) -> effect; they multiply with the bonus. */
const ITEM_BOOSTS = [
  { population: 1.1 },
  { production: { wood: 1.1 } },
  { production: { stone: 1.1 } },
  { production: { iron: 1.1 } },
  { production: { wood: 1.03, stone: 1.03, iron: 1.03 } },
  { recruit: { building: "barracks", factor: 1 / 1.1 } },
  { recruit: { building: "stable", factor: 1 / 1.1 } },
  { recruit: { building: "garage", factor: 1 / 1.1 } },
  { capacity: 1.25 },
];

// the village's bonus and boosts, as a list of effects
const effects = (village) => [bonusOf(village?.bonus), ...ITEM_BOOSTS.filter((_, bit) => (village?.itemBoosts ?? 0) & (1 << bit))].filter(Boolean);

/* The factor on the time to recruit in the given building (1 = none). */
export const recruitFactor = (village, building) =>
  effects(village).reduce((f, e) => (e.recruit?.building === building ? f * e.recruit.factor : f), 1);

/* The factor on one resource's production (res: wood / stone / iron), the warehouse and the farm (1 = none). */
export const productionFactor = (village, res) => effects(village).reduce((f, e) => f * (e.production?.[res] ?? 1), 1);
export const capacityFactor = (village) => effects(village).reduce((f, e) => f * (e.capacity ?? 1), 1);
export const populationFactor = (village) => effects(village).reduce((f, e) => f * (e.population ?? 1), 1);
