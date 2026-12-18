package edu.smarthome.patterns.strategy;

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
            case "":
                return new ComfortPolicy();
            default:
                throw new IllegalArgumentException("Unsupported energy policy");
        }
    }
}
