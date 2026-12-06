package tn.nabd.basira;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.protobuf.Timestamp;
import org.junit.jupiter.api.Test;
import tn.nabd.rassad.grpc.Signal;
import tn.nabd.rassad.grpc.EtatSignal;
import tn.nabd.rassad.grpc.Conscience;
import tn.nabd.rassad.grpc.Gravite;
import tn.nabd.rassad.grpc.Mesure;

class MappersTest {

    @Test
    void uneAlerteGrpcDevientUnObjetGraphQL() {
        Signal a = Signal.newBuilder().setAlertId("a1").setPatientId("PAT-000004")
                .setRaisedAt(Timestamp.newBuilder().setSeconds(1_700_000_000)).setSeverity(Gravite.CRITIQUE)
                .setNews2Score(9).setReason("NEWS2 = 9").setTrendWorsening(true).setStatus(EtatSignal.OPEN).build();
        var m = Mappers.alert(a);
        assertEquals("a1", m.get("id"));
        assertEquals("CRITIQUE", m.get("severity"));
        assertEquals("OPEN", m.get("status"));
        assertEquals(9, m.get("news2Score"));
        assertEquals("2023-11-14T22:13:20Z", m.get("raisedAt"));
    }

    @Test
    void uneMesureGrpcDevientUnObjetGraphQL() {
        var v = Mesure.newBuilder().setPatientId("PAT-000004").setHeartRate(148).setSpo2(90.5)
                .setConsciousness(Conscience.VOICE).setOnOxygen(true).build();
        var m = Mappers.vital(v);
        assertEquals(148, m.get("heartRate"));
        assertEquals(90.5, m.get("spo2"));
        assertEquals("VOICE", m.get("consciousness"));
        assertEquals(true, m.get("onOxygen"));
    }

    @Test
    void ordreDeGravite() {
        assertTrue(Mappers.rank("FAIBLE") < Mappers.rank("MOYENNE"));
        assertTrue(Mappers.rank("MOYENNE") < Mappers.rank("ELEVEE"));
        assertTrue(Mappers.rank("ELEVEE") < Mappers.rank("CRITIQUE"));
        assertEquals(0, Mappers.rank(null));
    }
}
