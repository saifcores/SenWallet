package sn.senwallet.reconciliation.infrastructure.adapter.out.statement;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import sn.senwallet.reconciliation.application.port.out.StatementPort;
import sn.senwallet.reconciliation.domain.model.Lines.ExternalLine;
import sn.senwallet.reconciliation.domain.model.Source;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class HttpStatements implements StatementPort {

    private static final ZoneId DAKAR = ZoneId.of("Africa/Dakar");
    private static final Set<String> SETTLED = Set.of("posted", "succeeded", "completed");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RestClient http = RestClient.create();
    private final S3Client s3;
    private final String bankAUrl;
    private final String bankBUrl;
    private final String bankAAccount;
    private final String bankBAccount;
    private final String pispiUrl;
    private final String waveUrl;
    private final String orangeUrl;

    public HttpStatements(
            S3Client s3,
            @Value("${recon.bank-a-url}") String bankAUrl,
            @Value("${recon.bank-b-url}") String bankBUrl,
            @Value("${recon.bank-a-account}") String bankAAccount,
            @Value("${recon.bank-b-account}") String bankBAccount,
            @Value("${recon.pispi-url}") String pispiUrl,
            @Value("${recon.wave-url}") String waveUrl,
            @Value("${recon.orange-url}") String orangeUrl) {
        this.s3 = s3;
        this.bankAUrl = bankAUrl;
        this.bankBUrl = bankBUrl;
        this.bankAAccount = bankAAccount;
        this.bankBAccount = bankBAccount;
        this.pispiUrl = pispiUrl;
        this.waveUrl = waveUrl;
        this.orangeUrl = orangeUrl;
    }

    @Override
    public List<ExternalLine> lines(Source source, LocalDate date) {
        return switch (source) {
            case BANK_A -> bank(bankAUrl, bankAAccount, date);
            case BANK_B -> bank(bankBUrl, bankBAccount, date);
            case PISPI -> settlement(pispiUrl + "/reports/settlement?date=" + date, "end_to_end_id", date);
            case WAVE -> settlement(waveUrl + "/settlement-files?date=" + date, "external_id", date);
            case ORANGE -> settlement(orangeUrl + "/settlement-files?date=" + date, "external_id", date);
            case COVERAGE -> List.of();
        };
    }

    @Override
    public OptionalLong floatAvailable(Source source) {
        if (!source.mobileMoney()) {
            return OptionalLong.empty();
        }
        var url = (source == Source.WAVE ? waveUrl : orangeUrl) + "/float";
        return OptionalLong.of(body(url).path("available").asLong());
    }

    private List<ExternalLine> bank(String baseUrl, String account, LocalDate date) {
        var tree = body(baseUrl + "/statements?account=" + account + "&date=" + date);
        var key = tree.path("object_key").asString();
        var bucket = tree.path("bucket").asString();
        var csv = s3.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(key).build()).asUtf8String();
        return StatementCsv.parse(csv);
    }

    private List<ExternalLine> settlement(String url, String idField, LocalDate date) {
        var at = date.atTime(12, 0).atZone(DAKAR).toInstant();
        var lines = new ArrayList<ExternalLine>();
        var nodes = body(url).path("lines");
        if (!nodes.isArray()) {
            return lines;
        }
        for (JsonNode node : nodes) {
            var status = node.path("status").asString();
            if (!SETTLED.contains(status)) {
                continue;
            }
            lines.add(new ExternalLine(node.path(idField).asString(), node.path("amount").asLong(), null, at));
        }
        return lines;
    }

    private JsonNode body(String url) {
        var raw = http.get().uri(url).retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new IllegalStateException("simulator " + url + " responded " + response.getStatusCode());
                })
                .body(String.class);
        return raw == null || raw.isBlank() ? JSON.missingNode() : JSON.readTree(raw);
    }
}
