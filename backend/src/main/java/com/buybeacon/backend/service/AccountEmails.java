package com.buybeacon.backend.service;

import com.buybeacon.backend.model.CompanyRole;
import org.springframework.web.util.HtmlUtils;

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

    public static AccountEmails companyInvitation(String companyName, CompanyRole role, String url) {
        String expiry = "Linkul e valabil 3 zile și merge o singură dată.";
        return role == CompanyRole.MANAGER
                ? withLink("Ești responsabil de magazin pe BuyBeacon",
                        companyName + " te-a adăugat ca responsabil de magazin. Pune-ți parola ca să intri.", url, expiry)
                : withLink("Contul firmei tale pe BuyBeacon",
                        "Contul firmei " + companyName + " e gata. Pune-ți parola ca să intri.", url, expiry);
    }

    public static AccountEmails companyPasswordReset(String url) {
        return withLink("Pune o parolă nouă pe BuyBeacon",
                "Deschide linkul ca să pui o parolă nouă la contul tău din portalul pentru firme.", url,
                "Linkul e valabil o oră și merge o singură dată. Dacă nu ai cerut tu asta, ignoră mesajul.");
    }

    private static AccountEmails withLink(String subject, String message, String url, String expiry) {
        return new AccountEmails(subject, message + "\n\n" + url + "\n\n" + expiry,
                "<p>" + HtmlUtils.htmlEscape(message, "UTF-8") + "</p><p><a href=\"" + url + "\">Pune parola</a></p><p>"
                        + expiry + "</p>");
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
