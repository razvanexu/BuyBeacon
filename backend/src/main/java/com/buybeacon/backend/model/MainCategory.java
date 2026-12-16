package com.buybeacon.backend.model;

public enum MainCategory {
    FOOD("fb", "Alimentar"),
    PHARMACY("hb-1-16", "Farmacie"),
    BEAUTY("hb", "Cosmetice și îngrijire"),
    HOME("hg", "Casă și grădină"),
    HARDWARE("ha", "Bricolaj"),
    ELECTRONICS("el", "Electronice"),
    CLOTHING("aa", "Îmbrăcăminte"),
    STATIONERY("os", "Papetărie"),
    BOOKS("me-1", "Cărți"),
    TOYS("tg", "Jucării"),
    BABY("bt", "Copii și bebeluși"),
    PETS("ap", "Animale de companie"),
    SPORT("sg", "Sport"),
    FURNITURE("fr", "Mobilă"),
    AUTO("vp", "Auto");

    private final String taxonomyId;
    private final String label;

    MainCategory(String taxonomyId, String label) {
        this.taxonomyId = taxonomyId;
        this.label = label;
    }

    public String getTaxonomyId() {
        return taxonomyId;
    }

    public String getLabel() {
        return label;
    }
}
