package tn.nabd.passerelle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SceauRegistreInjecteurTest {

    private static final String BODY = """
            <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:registre="http://nabd.tn/registre">\
            <soapenv:Body><registre:controlerAffiliationRequest><registre:patientId>PAT-000002</registre:patientId>\
            <registre:codeActe>CS</registre:codeActe></registre:controlerAffiliationRequest></soapenv:Body></soapenv:Envelope>""";

    private static int count(String s, String sub) {
        int n = 0;
        for (int i = s.indexOf(sub); i >= 0; i = s.indexOf(sub, i + 1)) n++;
        return n;
    }

    @Test
    void leHacheEstCeluiAttenduParWss4j() {
        // Même vecteur de test que dans registre (WSS4J) et dans l'orchestrateur
        assertEquals("IKtlI2J6LyBZlHTY7s1cyxXVh7M=",
                EnteteWsse.digest("0123456789abcdef".getBytes(StandardCharsets.UTF_8), "2026-11-24T12:00:00Z", "secret"));
    }

    @Test
    void ajouteUnEnteteAvantLeCorps() {
        String out = SceauRegistreInjecteur.inject(BODY, "registre-client", "secret");
        assertTrue(out.indexOf("Header") >= 0 && out.indexOf("Header") < out.indexOf("Body"));
        assertTrue(out.contains("<wsse:Username>registre-client</wsse:Username>"));
        assertTrue(out.contains("PasswordDigest"));
        assertFalse(out.contains(">secret<"), "jamais de mot de passe en clair");
        assertTrue(out.contains("PAT-000002"), "le corps de la requête est conservé");
    }

    @Test
    void remplaceUnEnteteDeSecuriteFourniParLeClient() {
        String forge = BODY.replace("<soapenv:Body>",
                "<soapenv:Header><wsse:Security xmlns:wsse=\"" + SceauRegistreInjecteur.WSSE_NS + "\"><wsse:UsernameToken>"
                        + "<wsse:Username>pirate</wsse:Username></wsse:UsernameToken></wsse:Security></soapenv:Header><soapenv:Body>");
        String out = SceauRegistreInjecteur.inject(forge, "registre-client", "secret");
        assertFalse(out.contains("pirate"), "l'en-tête fourni par le client est supprimé");
        assertEquals(1, count(out, "<wsse:Username>"));
        assertTrue(out.contains("registre-client"));
    }

    @Test
    void conserveLesAutresEntetes() {
        String avec = BODY.replace("<soapenv:Body>", "<soapenv:Header><x:Trace xmlns:x=\"urn:x\">abc</x:Trace></soapenv:Header><soapenv:Body>");
        String out = SceauRegistreInjecteur.inject(avec, "registre-client", "secret");
        assertTrue(out.contains("<x:Trace xmlns:x=\"urn:x\">abc</x:Trace>"));
        assertTrue(out.contains("wsse:UsernameToken"));
    }

    @Test
    void chaqueEnveloppeRecoitUnNonceNeuf() {
        String a = SceauRegistreInjecteur.inject(BODY, "registre-client", "secret");
        String b = SceauRegistreInjecteur.inject(BODY, "registre-client", "secret");
        assertFalse(a.replaceAll("(?s).*<wsse:Nonce[^>]*>([^<]*)</wsse:Nonce>.*", "$1")
                .equals(b.replaceAll("(?s).*<wsse:Nonce[^>]*>([^<]*)</wsse:Nonce>.*", "$1")));
    }

    @Test
    void sansMotDePasseDeServiceLEnveloppeNEstPasModifiee() {
        assertEquals(BODY, SceauRegistreInjecteur.inject(BODY, "registre-client", ""));
        assertEquals(BODY, SceauRegistreInjecteur.inject(BODY, "registre-client", null));
    }

    @Test
    void uneRequeteQuiNEstPasUneEnveloppeSoapPasseTelleQuelle() {
        assertEquals("pas du xml", SceauRegistreInjecteur.inject("pas du xml", "registre-client", "secret"));
        String autre = "<a><b/></a>";
        assertEquals(autre, SceauRegistreInjecteur.inject(autre, "registre-client", "secret"));
    }

    @Test
    void refuseLesEntitesExternes() {
        String xxe = "<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>" + BODY;
        assertEquals(xxe, SceauRegistreInjecteur.inject(xxe, "registre-client", "secret"));
    }
}
