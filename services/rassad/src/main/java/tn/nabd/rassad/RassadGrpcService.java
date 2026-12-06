package tn.nabd.rassad;

import io.grpc.Status;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tn.nabd.rassad.grpc.Signal;
import tn.nabd.rassad.grpc.ListeSignaux;
import tn.nabd.rassad.grpc.DemandeSignaux;
import tn.nabd.rassad.grpc.DemandeHistorique;
import tn.nabd.rassad.grpc.RefUsager;
import tn.nabd.rassad.grpc.BilanFlux;
import tn.nabd.rassad.grpc.DemandeSuivi;
import tn.nabd.rassad.grpc.RassadGrpc;
import tn.nabd.rassad.grpc.ListeMesures;
import tn.nabd.rassad.grpc.Mesure;

/** Implémentation du contrat contracts/rassad.proto. */
@Component
public class RassadGrpcService extends RassadGrpc.RassadImplBase {

    private static final Logger log = LoggerFactory.getLogger(RassadGrpcService.class);
    private static final int DEFAULT_VITALS = 20;
    private static final int DEFAULT_ALERTS = 50;
    private static final int MAX_LIMIT = 500;

    private final RassadService service;
    private final RassadRepository repo;
    private final SignalBus bus;

    public RassadGrpcService(RassadService service, RassadRepository repo, SignalBus bus) {
        this.service = service;
        this.repo = repo;
        this.bus = bus;
    }

    @Override
    public StreamObserver<Mesure> deverserConstantes(StreamObserver<BilanFlux> response) {
        return new StreamObserver<>() {
            long accepted = 0;
            long rejected = 0;

            @Override
            public void onNext(Mesure sample) {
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
                response.onNext(BilanFlux.newBuilder().setAccepted(accepted).setRejected(rejected).build());
                response.onCompleted();
            }
        };
    }

    @Override
    public void suivreSignaux(DemandeSuivi request, StreamObserver<Signal> response) {
        ServerCallStreamObserver<Signal> out = (ServerCallStreamObserver<Signal>) response;
        Runnable unsubscribe = bus.subscribe(request, out);
        out.setOnCancelHandler(unsubscribe);
        out.setOnCloseHandler(unsubscribe);
    }

    @Override
    public void derniereConstante(RefUsager request, StreamObserver<Mesure> response) {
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
    public void historiqueConstantes(DemandeHistorique request, StreamObserver<ListeMesures> response) {
        if (request.getPatientId().isBlank()) {
            response.onError(Status.INVALID_ARGUMENT.withDescription("patient_id obligatoire").asRuntimeException());
            return;
        }
        int limit = limit(request.getLimit(), DEFAULT_VITALS);
        response.onNext(ListeMesures.newBuilder().addAllSamples(repo.list(request.getPatientId(), limit)).build());
        response.onCompleted();
    }

    @Override
    public void listerSignaux(DemandeSignaux request, StreamObserver<ListeSignaux> response) {
        int limit = limit(request.getLimit(), DEFAULT_ALERTS);
        response.onNext(ListeSignaux.newBuilder()
                .addAllAlerts(repo.list(request.getPatientId(), request.getStatus(), limit)).build());
        response.onCompleted();
    }

    private static int limit(int requested, int byDefault) {
        return requested <= 0 ? byDefault : Math.min(requested, MAX_LIMIT);
    }
}
