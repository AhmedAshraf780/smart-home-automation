package edu.smarthome.patterns.strategy;

/**
 * Chooses the energy policy requested by the user.
 */
public class EnergyPolicies {

    private EnergyPolicies() {
    }

    public static EnergyPolicy choose(String name) {
        String selected = name == null ? "" : name.trim().toUpperCase();

        switch (selected) {
            case "ECO":
                return new EcoPolicy();
            case "AWAY":
                return new AwayPolicy();
            case "COMFORT":
            default:
                return new ComfortPolicy();
        }
    }
}
