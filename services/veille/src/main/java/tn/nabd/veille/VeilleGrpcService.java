package tn.nabd.veille;

import io.grpc.Status;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tn.nabd.veille.grpc.Signal;
import tn.nabd.veille.grpc.ListeAlertes;
import tn.nabd.veille.grpc.DemandeAlertes;
import tn.nabd.veille.grpc.DemandeHistorique;
import tn.nabd.veille.grpc.RefPatient;
import tn.nabd.veille.grpc.BilanTransmission;
import tn.nabd.veille.grpc.DemandeSurveillance;
import tn.nabd.veille.grpc.VeilleGrpc;
import tn.nabd.veille.grpc.ListeReleves;
import tn.nabd.veille.grpc.Releve;

/** Implémentation du contrat contracts/veille.proto. */
@Component
public class VeilleGrpcService extends VeilleGrpc.VeilleImplBase {

    private static final Logger log = LoggerFactory.getLogger(VeilleGrpcService.class);
    private static final int DEFAULT_VITALS = 20;
    private static final int DEFAULT_ALERTS = 50;
    private static final int MAX_LIMIT = 500;

    private final VeilleService service;
    private final VeilleRepository repo;
    private final SignalBus bus;

    public VeilleGrpcService(VeilleService service, VeilleRepository repo, SignalBus bus) {
        this.service = service;
        this.repo = repo;
        this.bus = bus;
    }

    @Override
    public StreamObserver<Releve> transmettreReleves(StreamObserver<BilanTransmission> response) {
        return new StreamObserver<>() {
            long accepted = 0;
            long rejected = 0;

            @Override
            public void onNext(Releve sample) {
                try {
                    service.process(sample);
                    accepted++;
                } catch (IllegalArgumentException e) {
                    rejected++;
                    service.countRejected();
                    log.warn("mesure rejetée : {}", e.getMessage());
                } catch (RuntimeException e) {
                    rejected++;
                    service.countRejected();
                    log.error("erreur de traitement d'une mesure", e);
                }
            }

            @Override
            public void onError(Throwable t) {
                log.warn("flux de mesures interrompu après {} mesures : {}", accepted, t.toString());
            }

            @Override
            public void onCompleted() {
                response.onNext(BilanTransmission.newBuilder().setAccepted(accepted).setRejected(rejected).build());
                response.onCompleted();
            }
        };
    }

    @Override
    public void surveillerAlertes(DemandeSurveillance request, StreamObserver<Signal> response) {
        ServerCallStreamObserver<Signal> out = (ServerCallStreamObserver<Signal>) response;
        Runnable unsubscribe = bus.subscribe(request, out);
        out.setOnCancelHandler(unsubscribe);
        out.setOnCloseHandler(unsubscribe);
    }

    @Override
    public void dernierReleve(RefPatient request, StreamObserver<Releve> response) {
        if (request.getPatientId().isBlank()) {
            response.onError(Status.INVALID_ARGUMENT.withDescription("patient_id obligatoire").asRuntimeException());
            return;
        }
        repo.latest(request.getPatientId()).ifPresentOrElse(
                v -> { response.onNext(v); response.onCompleted(); },
                () -> response.onError(Status.NOT_FOUND
                        .withDescription("aucune mesure pour " + request.getPatientId()).asRuntimeException()));
    }

    @Override
    public void historiqueReleves(DemandeHistorique request, StreamObserver<ListeReleves> response) {
        if (request.getPatientId().isBlank()) {
            response.onError(Status.INVALID_ARGUMENT.withDescription("patient_id obligatoire").asRuntimeException());
            return;
        }
        int limit = limit(request.getLimit(), DEFAULT_VITALS);
        response.onNext(ListeReleves.newBuilder().addAllSamples(repo.list(request.getPatientId(), limit)).build());
        response.onCompleted();
    }

    @Override
    public void listerAlertes(DemandeAlertes request, StreamObserver<ListeAlertes> response) {
        int limit = limit(request.getLimit(), DEFAULT_ALERTS);
        response.onNext(ListeAlertes.newBuilder()
                .addAllAlerts(repo.list(request.getPatientId(), request.getStatus(), limit)).build());
        response.onCompleted();
    }

    private static int limit(int requested, int byDefault) {
        return requested <= 0 ? byDefault : Math.min(requested, MAX_LIMIT);
    }
}
