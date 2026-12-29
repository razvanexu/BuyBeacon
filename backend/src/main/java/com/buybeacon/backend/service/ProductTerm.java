package com.buybeacon.backend.service;

import java.util.List;
import java.util.Set;

record ProductTerm(String text, Presence presence) {

    enum Presence {
        PRESENT,
        IMPLIED,
        ABSENT,
        UNCLEAR
    }

    static List<ProductTerm> parse(String name) {
        return ProductTermParser.parse(name);
    }

    boolean isSameAs(ProductTerm other) {
        return stated() == other.stated() && hasSameText(other);
    }

    boolean isOppositeOf(ProductTerm other) {
        return (stated() == Presence.ABSENT || other.stated() == Presence.ABSENT)
                && stated() != other.stated() && hasSameText(other);
    }

    Set<String> wordStarts() {
        return hasDigit(text) ? Set.of() : WordMatch.wordStarts(text);
    }

    boolean hasOneStart() {
        return !hasDigit(text) && WordMatch.hasOneStart(text);
    }

    boolean isRequired() {
        return presence != Presence.IMPLIED;
    }

    boolean isQualifier() {
        return isRequired() && (presence != Presence.PRESENT || hasDigit(text));
    }

    private Presence stated() {
        return presence == Presence.IMPLIED ? Presence.PRESENT : presence;
    }

    private boolean hasSameText(ProductTerm other) {
        return hasDigit(text) || hasDigit(other.text)
                ? Quantity.areSame(text, other.text)
                : WordMatch.between(text, other.text).isSameProduct();
    }

    private static boolean hasDigit(String text) {
        return text.chars().anyMatch(Character::isDigit);
    }
}
