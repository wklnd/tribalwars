package se.oscarwiklund.twlan2.backend.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;

import java.time.Instant;
import java.util.*;

// Noble claims: visible to the claimer and their tribe-mates; one claim per village within a tribe.
@Service
public class ClaimService {

    public record Claim(Long villageId, String player, boolean mine) {}

    static final int MAX_CLAIMS = 50;

    private final VillageClaimRepository claims;
    private final VillageRepository villages;
    private final AccountRepository accounts;
    private final TribeMemberRepository members;

    public ClaimService(VillageClaimRepository claims, VillageRepository villages, AccountRepository accounts, TribeMemberRepository members) {
        this.claims = claims;
        this.villages = villages;
        this.accounts = accounts;
        this.members = members;
    }

    // The claimer and everybody in their tribe.
    private Set<Long> team(Long worldId, Long accountId) {
        Set<Long> out = new HashSet<>(Set.of(accountId));
        members.findByWorldIdAndAccountId(worldId, accountId)
                .ifPresent(m -> members.findByTribeId(m.getTribeId()).forEach(x -> out.add(x.getAccountId())));
        return out;
    }

    @Transactional(readOnly = true)
    public List<Claim> visible(Account me, World world) {
        Set<Long> team = team(world.getId(), me.getId());
        Map<Long, String> names = new HashMap<>();
        List<Claim> out = new ArrayList<>();
        for (VillageClaim c : claims.findByWorldId(world.getId())) {
            if (!team.contains(c.getAccountId())) continue;
            String name = names.computeIfAbsent(c.getAccountId(), id -> accounts.findById(id).map(Account::getUsername).orElse("?"));
            out.add(new Claim(c.getVillageId(), name, c.getAccountId().equals(me.getId())));
        }
        return out;
    }

    @Transactional
    public List<Claim> claim(Account me, World world, Long villageId) {
        Village v = villages.findById(villageId).filter(x -> x.getWorld() != null && x.getWorld().getId().equals(world.getId()))
                .orElseThrow(() -> new IllegalArgumentException("This village does not exist."));
        if (v.getOwner() != null && v.getOwner().getId().equals(me.getId())) throw new IllegalArgumentException("You cannot claim your own village.");
        Set<Long> team = team(world.getId(), me.getId());
        for (VillageClaim c : claims.findByVillageId(villageId)) {
            if (team.contains(c.getAccountId())) {
                String who = c.getAccountId().equals(me.getId()) ? "you" : accounts.findById(c.getAccountId()).map(Account::getUsername).orElse("?");
                throw new IllegalArgumentException("This village is already claimed by " + who + ".");
            }
        }
        if (claims.findByAccountId(me.getId()).stream().filter(c -> c.getWorldId().equals(world.getId())).count() >= MAX_CLAIMS) {
            throw new IllegalArgumentException("You can claim at most " + MAX_CLAIMS + " villages.");
        }
        VillageClaim c = new VillageClaim();
        c.setWorldId(world.getId());
        c.setVillageId(villageId);
        c.setAccountId(me.getId());
        c.setCreatedAt(Instant.now());
        claims.save(c);
        return visible(me, world);
    }

    @Transactional
    public List<Claim> unclaim(Account me, World world, Long villageId) {
        claims.deleteAll(claims.findByVillageId(villageId).stream().filter(c -> c.getAccountId().equals(me.getId())).toList());
        return visible(me, world);
    }

    // Conquered or deleted: the claims on it are done.
    @Transactional
    public void dropVillage(Long villageId) {
        claims.deleteAll(claims.findByVillageId(villageId));
    }

    @Transactional
    public void deleteAccountData(Long accountId) {
        claims.deleteAll(claims.findByAccountId(accountId));
    }
}
