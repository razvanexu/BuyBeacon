package com.buybeacon.backend.service;

public record AccountEmails(String subject, String text, String html) {

    public static AccountEmails registration(String code) {
        return withCode("Confirmă contul BuyBeacon", "Introdu codul pentru a confirma adresa de email.", code);
    }

    public static AccountEmails reset(String code) {
        return withCode("Resetează parola BuyBeacon", "Introdu codul pentru a reseta parola contului.", code);
    }

    public static AccountEmails change(String code) {
        return withCode("Confirmă schimbarea parolei BuyBeacon", "Introdu codul pentru a confirma schimbarea parolei.", code);
    }

    public static AccountEmails alreadyRegistered() {
        return notice("Ai deja un cont BuyBeacon",
                "Există deja un cont cu această adresă. Dacă ai uitat parola, folosește opțiunea „Ai uitat parola?” din aplicație.");
    }

    public static AccountEmails passwordChanged() {
        return notice("Parola contului BuyBeacon a fost schimbată",
                "Parola contului tău a fost schimbată. Dacă nu ai solicitat această schimbare, folosește opțiunea de resetare a parolei.");
    }

    private static AccountEmails withCode(String subject, String message, String code) {
        String expiry = "Codul este valabil 15 minute. Dacă nu ai solicitat acest cod, ignoră mesajul.";
        return new AccountEmails(subject, message + "\n\n" + code + "\n\n" + expiry,
                "<p>" + message + "</p><p><strong>" + code + "</strong></p><p>" + expiry + "</p>");
    }

    private static AccountEmails notice(String subject, String message) {
        return new AccountEmails(subject, message, "<p>" + message + "</p>");
    }
}
