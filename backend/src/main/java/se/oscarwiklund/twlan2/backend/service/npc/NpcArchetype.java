package se.oscarwiklund.twlan2.backend.service.npc;

import java.util.Locale;

// The role an NPC plays. Stable per NPC (see NpcProfiles); the admin can change it. The archetype shapes what the
// NPC builds, recruits and attacks, how it reacts and whether it expands (later phases read the fields below).
public enum NpcArchetype {
    // Economy first, light cavalry, raids barbarians in a loop, avoids real fights.
    FARMER("Farmer"),
    // Offence early, targets weak players and enemy tribes, retaliates.
    RAIDER("Raider"),
    // Wall and defence, keeps a home reserve, sends and asks support.
    TURTLE("Turtle"),
    // Builds toward the Academy and conquers villages with noblemen.
    CONQUEROR("Conqueror"),
    // Market early, balances resources through offers, big storage.
    TRADER("Trader"),
    // The mix.
    BALANCED("Balanced");

    public final String label;

    // How eager the archetype is to send attacks (1 = average): a multiplier of the difficulty's raid chance.
    public double drive() {
        return switch (this) {
            case RAIDER -> 1.6;
            case FARMER -> 1.3;
            case CONQUEROR -> 1.1;
            case BALANCED -> 1.0;
            case TRADER -> 0.5;
            case TURTLE -> 0.35;
        };
    }

    // How it treats others. proximityCap: how far neighbours alone push hostility; territory: neighbourhood in fields.
    public record Traits(double territoriality, double proximityCap, double territory, double loyalty, double caution,
                         double retaliation, boolean conquers) {}

    public Traits traits() {
        return switch (this) {
            case FARMER -> new Traits(0, 0, 0, 0.2, 0.8, 0.6, false);
            case RAIDER -> new Traits(0.5, 3.5, 10, 0.5, 0.3, 1.2, false);
            case TURTLE -> new Traits(0, 0, 0, 0.6, 0.9, 0.3, false);
            case CONQUEROR -> new Traits(1.0, 7, 15, 0.6, 0.2, 1.0, true);
            case TRADER -> new Traits(0, 0, 0, 0.3, 0.9, 0.4, false);
            case BALANCED -> new Traits(0.3, 1.5, 10, 0.5, 0.5, 0.8, true);
        };
    }

    // With a stable personal variation of x0.8..1.2.
    public Traits traits(long accountId) {
        Traits t = traits();
        java.util.Random r = new java.util.Random(accountId * 2654435761L + 11);
        double a = 0.8 + 0.4 * r.nextDouble(), b = 0.8 + 0.4 * r.nextDouble(), c = 0.8 + 0.4 * r.nextDouble(), d = 0.8 + 0.4 * r.nextDouble();
        return new Traits(t.territoriality() * a, t.proximityCap(), t.territory(), Math.min(1, t.loyalty() * b), Math.min(1, t.caution() * c),
                t.retaliation() * d, t.conquers());
    }

    NpcArchetype(String label) { this.label = label; }

    public static NpcArchetype parse(String name) {
        if (name == null) return BALANCED;
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return BALANCED;
        }
    }

    public static boolean isValid(String name) {
        if (name == null) return false;
        try {
            valueOf(name.trim().toUpperCase(Locale.ROOT));
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
