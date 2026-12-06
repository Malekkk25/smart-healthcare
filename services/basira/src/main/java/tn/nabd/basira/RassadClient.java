package tn.nabd.basira;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import io.grpc.stub.StreamObserver;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tn.nabd.rassad.grpc.Signal;
import tn.nabd.rassad.grpc.EtatSignal;
import tn.nabd.rassad.grpc.DemandeSignaux;
import tn.nabd.rassad.grpc.DemandeHistorique;
import tn.nabd.rassad.grpc.RefUsager;
import tn.nabd.rassad.grpc.DemandeSuivi;
import tn.nabd.rassad.grpc.RassadGrpc;

/** Client gRPC du service de télémétrie. Chaque appel porte x-correlation-id et un délai maximal. */
@Component
public class RassadClient implements DisposableBean {

    static final Metadata.Key<String> CORRELATION = Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER);

    private final ManagedChannel channel;
    private final RassadGrpc.RassadBlockingStub blocking;
    private final RassadGrpc.RassadStub async;
    private final int timeoutMs;

    public RassadClient(BasiraProperties props) {
        this.channel = ManagedChannelBuilder.forTarget(props.telemetryTarget()).usePlaintext().build();
        this.blocking = RassadGrpc.newBlockingStub(channel);
        this.async = RassadGrpc.newStub(channel);
        this.timeoutMs = props.timeoutMs();
    }

    private RassadGrpc.RassadBlockingStub stub(String correlationId) {
        Metadata headers = new Metadata();
        headers.put(CORRELATION, correlationId);
        return blocking.withDeadlineAfter(timeoutMs, TimeUnit.MILLISECONDS)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));
    }

    /** Vide si le patient n'a aucune mesure (NOT_FOUND). */
    public Mono<Map<String, Object>> latestVital(String patientId, String correlationId) {
        return Mono.fromCallable(() -> Mappers.vital(
                        stub(correlationId).derniereConstante(RefUsager.newBuilder().setPatientId(patientId).build())))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorResume(StatusRuntimeException.class,
                        e -> e.getStatus().getCode() == Status.Code.NOT_FOUND ? Mono.empty() : Mono.error(e));
    }

    public Mono<List<Map<String, Object>>> vitals(String patientId, int limit, String correlationId) {
        return Mono.fromCallable(() -> stub(correlationId)
                        .historiqueConstantes(DemandeHistorique.newBuilder().setPatientId(patientId).setLimit(limit).build())
                        .getSamplesList().stream().map(Mappers::vital).toList())
                .subscribeOn(Schedulers.boundedElastic());
    }

    /** patientId vide ou null = tous ; status null = tous. */
    public Mono<List<Map<String, Object>>> alerts(String patientId, String status, int limit, String correlationId) {
        DemandeSignaux.Builder b = DemandeSignaux.newBuilder().setLimit(limit);
        if (patientId != null) b.setPatientId(patientId);
        if (status != null) b.setStatus(EtatSignal.valueOf(status));
        return Mono.fromCallable(() -> stub(correlationId).listerSignaux(b.build())
                        .getAlertsList().stream().map(Mappers::alert).toList())
                .subscribeOn(Schedulers.boundedElastic());
    }

    /** Flux continu de toutes les alertes (SuivreSignaux). */
    public void suivreSignaux(StreamObserver<Signal> observer) {
        Metadata headers = new Metadata();
        headers.put(CORRELATION, "basira-subscription");
        async.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                .suivreSignaux(DemandeSuivi.getDefaultInstance(), observer);
    }

    @Override
    public void destroy() {
        channel.shutdown();
    }
}
