package tn.nabd.gateway;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SoapPatientGuardTest {

    private static String soap(String patientBlock) {
        return "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" xmlns:ehr=\"http://nabd.tn/ehr\">"
                + "<soapenv:Body><ehr:getCareHistoryRequest>" + patientBlock
                + "</ehr:getCareHistoryRequest></soapenv:Body></soapenv:Envelope>";
    }

    @Test
    void lePatientPeutInterrogerSonPropreDossier() {
        assertTrue(SoapPatientGuard.allowed(soap("<ehr:patientId>PAT-000002</ehr:patientId>"), "PAT-000002"));
        assertTrue(SoapPatientGuard.allowed(soap("<patientId> PAT-000002 </patientId>"), "PAT-000002"));
    }

    @Test
    void lePatientNePeutPasInterrogerUnAutreDossier() {
        assertFalse(SoapPatientGuard.allowed(soap("<ehr:patientId>PAT-000004</ehr:patientId>"), "PAT-000002"));
    }

    @Test
    void unSecondPatientIdOuUneFormeInhabitueleEstRefuse() {
        assertFalse(SoapPatientGuard.allowed(
                soap("<ehr:patientId>PAT-000002</ehr:patientId><ehr:patientId>PAT-000004</ehr:patientId>"), "PAT-000002"));
        assertFalse(SoapPatientGuard.allowed(
                soap("<ehr:patientId>PAT-000002</ehr:patientId><ehr:patientId><![CDATA[PAT-000004]]></ehr:patientId>"),
                "PAT-000002"));
        assertFalse(SoapPatientGuard.allowed(soap("<ehr:patientId>PAT&#45;000002</ehr:patientId>"), "PAT-000002"));
    }

    @Test
    void sansPatientIdOuSansJetonLaRequeteEstRefusee() {
        assertFalse(SoapPatientGuard.allowed(soap(""), "PAT-000002"));
        assertFalse(SoapPatientGuard.allowed(null, "PAT-000002"));
        assertFalse(SoapPatientGuard.allowed(soap("<ehr:patientId>PAT-000002</ehr:patientId>"), null));
    }
}
