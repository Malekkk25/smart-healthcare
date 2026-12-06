package tn.nabd.vigie;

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
import tn.nabd.veille.grpc.Signal;
import tn.nabd.veille.grpc.EtatSignal;
import tn.nabd.veille.grpc.DemandeAlertes;
import tn.nabd.veille.grpc.DemandeHistorique;
import tn.nabd.veille.grpc.RefPatient;
import tn.nabd.veille.grpc.DemandeSurveillance;
import tn.nabd.veille.grpc.VeilleGrpc;

/** Client gRPC du service de télémétrie. Chaque appel porte x-correlation-id et un délai maximal. */
@Component
public class VeilleClient implements DisposableBean {

    static final Metadata.Key<String> CORRELATION = Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER);

    private final ManagedChannel channel;
    private final VeilleGrpc.VeilleBlockingStub blocking;
    private final VeilleGrpc.VeilleStub async;
    private final int timeoutMs;

    public VeilleClient(VigieProperties props) {
        this.channel = ManagedChannelBuilder.forTarget(props.telemetryTarget()).usePlaintext().build();
        this.blocking = VeilleGrpc.newBlockingStub(channel);
        this.async = VeilleGrpc.newStub(channel);
        this.timeoutMs = props.timeoutMs();
    }

    private VeilleGrpc.VeilleBlockingStub stub(String correlationId) {
        Metadata headers = new Metadata();
        headers.put(CORRELATION, correlationId);
        return blocking.withDeadlineAfter(timeoutMs, TimeUnit.MILLISECONDS)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));
    }

    /** Vide si le patient n'a aucune mesure (NOT_FOUND). */
    public Mono<Map<String, Object>> latestVital(String patientId, String correlationId) {
        return Mono.fromCallable(() -> Mappers.vital(
                        stub(correlationId).dernierReleve(RefPatient.newBuilder().setPatientId(patientId).build())))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorResume(StatusRuntimeException.class,
                        e -> e.getStatus().getCode() == Status.Code.NOT_FOUND ? Mono.empty() : Mono.error(e));
    }

    public Mono<List<Map<String, Object>>> vitals(String patientId, int limit, String correlationId) {
        return Mono.fromCallable(() -> stub(correlationId)
                        .historiqueReleves(DemandeHistorique.newBuilder().setPatientId(patientId).setLimit(limit).build())
                        .getSamplesList().stream().map(Mappers::vital).toList())
                .subscribeOn(Schedulers.boundedElastic());
    }

    /** patientId vide ou null = tous ; status null = tous. */
    public Mono<List<Map<String, Object>>> alerts(String patientId, String status, int limit, String correlationId) {
        DemandeAlertes.Builder b = DemandeAlertes.newBuilder().setLimit(limit);
        if (patientId != null) b.setPatientId(patientId);
        if (status != null) b.setStatus(EtatSignal.valueOf(status));
        return Mono.fromCallable(() -> stub(correlationId).listerAlertes(b.build())
                        .getAlertsList().stream().map(Mappers::alert).toList())
                .subscribeOn(Schedulers.boundedElastic());
    }

    /** Flux continu de toutes les alertes (SurveillerAlertes). */
    public void surveillerAlertes(StreamObserver<Signal> observer) {
        Metadata headers = new Metadata();
        headers.put(CORRELATION, "vigie-subscription");
        async.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                .surveillerAlertes(DemandeSurveillance.getDefaultInstance(), observer);
    }

    @Override
    public void destroy() {
        channel.shutdown();
    }
}
