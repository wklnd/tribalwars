package se.oscarwiklund.twlan2.backend.service;

import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.service.npc.NpcLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// A player attacking an NPC of their own tribe (NPCs never fight tribe-mates back).
@Service
public class TribeMateAttacks {

    private final TribeService tribes;
    private final MailService mail;
    private final NpcLogService npcLog;

    public TribeMateAttacks(TribeService tribes, MailService mail, NpcLogService npcLog) {
        this.tribes = tribes;
        this.mail = mail;
        this.npcLog = npcLog;
    }

    // NPC duke: warns once, then kicks. Player-ruled tribe: the attacked NPC leaves. Never throws.
    @Transactional
    public void onTribeMateAttack(Movement m) {
        Village origin = m.getOriginVillage(), target = m.getTargetVillage();
        Account player = origin.getOwner(), npc = target.getOwner();
        World world = origin.getWorld();
        if (m.getType() != MovementType.ATTACK || m.isSelfAttack() || world == null) return;
        if (player == null || player.isNpc() || npc == null || !npc.isNpc() || !tribes.sameTribe(player, npc, world)) return;
        Tribe tribe = tribes.tribeOf(player, world).orElseThrow();
        Account duke = tribes.npcDuke(tribe.getId());
        try {
            if (duke == null) {
                tribes.leave(npc, world);
                npcLog.add(world, npc, target, "WAR", player.getUsername() + " attacked a tribe-mate: " + npc.getUsername() + " left " + tribe.getTag());
            } else if (tribes.warn(player, world)) {
                npcLog.add(world, duke, target, "WAR", player.getUsername() + " attacked tribe-mate " + npc.getUsername() + ": warned");
                if (mail.accepts(player, world, duke)) {
                    mail.send(duke, world, List.of(player.getUsername()), "Warning",
                            "You attacked " + target.getName() + " (" + target.getX() + "|" + target.getY() + "), the village of our tribe-mate "
                                    + npc.getUsername() + ". This is your only warning: attack one of us again and you are out of " + tribe.getTag() + ".");
                }
            } else {
                tribes.kick(duke, world, player.getId());
                npcLog.add(world, duke, target, "WAR", player.getUsername() + " attacked tribe-mate " + npc.getUsername() + " again: kicked from " + tribe.getTag());
                if (mail.accepts(player, world, duke)) {
                    mail.send(duke, world, List.of(player.getUsername()), "Kicked",
                            "You were warned. You attacked " + npc.getUsername() + " again, so you are no longer a member of " + tribe.getTag() + ".");
                }
            }
        } catch (TribeService.TribeException e) {
            // a refused leave/kick: the attack goes ahead without consequences in the tribe
        }
    }
}
