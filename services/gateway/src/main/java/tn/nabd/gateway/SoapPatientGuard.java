package tn.nabd.gateway;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Un PATIENT ne peut interroger le SOAP que pour son propre dossier : tous les éléments patientId du corps
 * doivent valoir l'identifiant de son jeton. Refus par défaut : aucun patientId, ou une forme inhabituelle
 * (CDATA, entité, élément imbriqué) que l'on ne sait pas lire sûrement, est rejeté.
 */
public final class SoapPatientGuard {

    private static final Pattern OPENING = Pattern.compile("<(?:[\\w.-]+:)?patientId(?=[\\s>/])");
    private static final Pattern FULL =
            Pattern.compile("<(?:[\\w.-]+:)?patientId\\s*>\\s*([^<>&]*?)\\s*</(?:[\\w.-]+:)?patientId\\s*>");

    private SoapPatientGuard() {}

    public static boolean allowed(String body, String tokenPatientId) {
        if (body == null || tokenPatientId == null) {
            return false;
        }
        int openings = 0;
        for (Matcher m = OPENING.matcher(body); m.find(); ) {
            openings++;
        }
        int read = 0;
        for (Matcher m = FULL.matcher(body); m.find(); ) {
            read++;
            if (!m.group(1).equals(tokenPatientId)) {
                return false;
            }
        }
        return openings > 0 && openings == read;
    }
}
