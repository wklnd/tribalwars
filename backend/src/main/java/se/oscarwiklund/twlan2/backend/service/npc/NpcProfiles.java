package se.oscarwiklund.twlan2.backend.service.npc;

import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.domain.NpcProfile;
import se.oscarwiklund.twlan2.backend.domain.World;
import se.oscarwiklund.twlan2.backend.repo.NpcProfileRepository;
import se.oscarwiklund.twlan2.backend.service.WorldSettings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Random;

// The archetype and skill of every NPC. Created on first use from the account id (so an NPC always plays the same way,
// also NPCs that already existed before profiles did); an admin can change or choose them.
@Service
public class NpcProfiles {

    private final NpcProfileRepository profiles;

    public NpcProfiles(NpcProfileRepository profiles) {
        this.profiles = profiles;
    }

    // The default archetype of an account: a fixed spread over the archetypes.
    public static NpcArchetype defaultArchetype(long accountId) {
        double x = new Random(accountId * 40503L + 7).nextDouble();
        if (x < 0.18) return NpcArchetype.FARMER;
        if (x < 0.36) return NpcArchetype.RAIDER;
        if (x < 0.50) return NpcArchetype.TURTLE;
        if (x < 0.64) return NpcArchetype.CONQUEROR;
        if (x < 0.78) return NpcArchetype.TRADER;
        return NpcArchetype.BALANCED;
    }

    // The personality mix of NPCs created on a world of this difficulty (shares of FARMER, TRADER, TURTLE, BALANCED, RAIDER, CONQUEROR).
    static double[] mix(NpcDifficulty d) {
        return switch (d.name()) {
            case "normal" -> new double[]{25, 15, 15, 25, 12, 8};
            case "hard" -> new double[]{15, 10, 10, 25, 22, 18};
            case "brutal" -> new double[]{10, 5, 5, 20, 30, 30};
            default -> new double[]{35, 25, 25, 15, 0, 0};
        };
    }

    public static NpcArchetype defaultArchetype(long accountId, NpcDifficulty d) {
        NpcArchetype[] order = {NpcArchetype.FARMER, NpcArchetype.TRADER, NpcArchetype.TURTLE, NpcArchetype.BALANCED, NpcArchetype.RAIDER, NpcArchetype.CONQUEROR};
        double[] shares = mix(d);
        double x = new Random(accountId * 40503L + 7).nextDouble() * 100;
        for (int i = 0; i < order.length; i++) {
            x -= shares[i];
            if (x < 0) return order[i];
        }
        return NpcArchetype.BALANCED;
    }

    // A new NPC of this world: its archetype is drawn from the world's difficulty mix.
    @Transactional
    public NpcProfile create(Account npc, World world) {
        return profiles.findByAccountId(npc.getId()).orElseGet(() -> {
            NpcProfile p = new NpcProfile();
            p.setAccountId(npc.getId());
            p.setArchetype(defaultArchetype(npc.getId(), NpcDifficulty.of(world)).name());
            p.setSkill(defaultSkill(npc.getId(), WorldSettings.number(world, "npcMaxSkill"))); // scaled down to the world's cap, keeps the spread
            return profiles.save(p);
        });
    }

    // The default skill of an account, 0.35 .. 1.
    public static double defaultSkill(long accountId) {
        Random r = new Random(accountId * 40503L + 7);
        r.nextDouble();
        return 0.35 + 0.65 * r.nextDouble();
    }

    public static double defaultSkill(long accountId, double maxPercent) {
        return defaultSkill(accountId) * Math.max(0, Math.min(100, maxPercent)) / 100.0;
    }

    // The skill the NPC plays with: the difficulty's skill scaled by the NPC's own (a 0.5 NPC plays exactly at the preset's level).
    public static double effectiveSkill(NpcDifficulty difficulty, double profileSkill) {
        return Math.max(0, Math.min(1, difficulty.skill() * (0.6 + 0.8 * profileSkill)));
    }

    @Transactional
    public NpcProfile profileOf(Account npc) {
        return profiles.findByAccountId(npc.getId()).orElseGet(() -> {
            NpcProfile p = new NpcProfile();
            p.setAccountId(npc.getId());
            p.setArchetype(defaultArchetype(npc.getId()).name());
            p.setSkill(defaultSkill(npc.getId()));
            return profiles.save(p);
        });
    }

    // Sets the archetype (null / "random" keeps or draws the default) and skill in percent (null keeps / draws the default).
    @Transactional
    public NpcProfile update(Account npc, String archetype, Integer skillPercent) {
        NpcProfile p = profileOf(npc);
        if (archetype != null && !archetype.isBlank() && !archetype.equalsIgnoreCase("random")) {
            if (!NpcArchetype.isValid(archetype)) throw new IllegalArgumentException("Unknown archetype: " + archetype);
            p.setArchetype(NpcArchetype.parse(archetype).name());
        }
        if (skillPercent != null) {
            if (skillPercent < 0 || skillPercent > 100) throw new IllegalArgumentException("Skill is 0 to 100");
            p.setSkill(skillPercent / 100.0);
        }
        return profiles.save(p);
    }

    @Transactional
    public void deleteAccountData(Long accountId) { profiles.deleteByAccountId(accountId); }
}
