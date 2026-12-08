package tn.nabd.gateway;

import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.cloud.gateway.filter.factory.rewrite.ModifyRequestBodyGatewayFilterFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Filtre « SoapSecurity » (voir application.yml) : réécrit le corps des requêtes SOAP pour y ajouter l'en-tête WS-Security
 * du compte de service. Il s'exécute après l'authentification JWT, donc seuls les utilisateurs connectés atteignent le SOAP ;
 * un PATIENT n'est autorisé que si le patientId du message est celui de son jeton (SoapPatientGuard).
 */
@Component
public class SoapSecurityGatewayFilterFactory extends AbstractGatewayFilterFactory<SoapSecurityGatewayFilterFactory.Config> {

    public static class Config {}

    private final ModifyRequestBodyGatewayFilterFactory modifyBody;
    private final AppProperties props;

    public SoapSecurityGatewayFilterFactory(ModifyRequestBodyGatewayFilterFactory modifyBody, AppProperties props) {
        super(Config.class);
        this.modifyBody = modifyBody;
        this.props = props;
    }

    @Override
    public GatewayFilter apply(Config config) {
        var ehr = props.ehr();
        var rewrite = new ModifyRequestBodyGatewayFilterFactory.Config()
                .setRewriteFunction(String.class, String.class,
                        (exchange, body) -> {
                            var headers = exchange.getRequest().getHeaders();
                            if (AccessRules.PATIENT.equals(headers.getFirst("X-User-Role"))
                                    && !SoapPatientGuard.allowed(body, headers.getFirst("X-Patient-Id"))) {
                                return Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN,
                                        "Un patient ne peut accéder qu'à ses propres données."));
                            }
                            return Mono.just(SoapSecurityInjector.inject(body, ehr.username(), ehr.password()));
                        });
        return modifyBody.apply(rewrite);
    }
}
