package sn.senwallet.reconciliation.infrastructure.adapter.in.web;

import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import sn.senwallet.reconciliation.application.port.in.RunReconciliationUseCase;
import sn.senwallet.reconciliation.application.port.in.RunReconciliationUseCase.RunView;
import sn.senwallet.reconciliation.domain.model.Source;

@RestController
public class ReconciliationController {

    private final RunReconciliationUseCase runs;

    public ReconciliationController(RunReconciliationUseCase runs) {
        this.runs = runs;
    }

    @PostMapping("/reconciliation-runs")
    public RunResponse run(@RequestBody(required = false) RunRequest body) {
        if (body == null) {
            throw new IllegalArgumentException("body is required");
        }
        LocalDate date;
        try {
            date = LocalDate.parse(body.date());
        } catch (RuntimeException failure) {
            throw new IllegalArgumentException("date must be a business date");
        }
        return RunResponse.of(runs.run(Source.parse(body.source()), date));
    }

    public record RunRequest(String source, String date) {
    }

    public record RunResponse(
            String id,
            String source,
            String date,
            int matchCount,
            int breakCount,
            Boolean breach,
            List<BreakResponse> breaks) {

        static RunResponse of(RunView view) {
            return new RunResponse(
                    view.id().toString(),
                    view.source().label(),
                    view.date().toString(),
                    view.matchCount(),
                    view.breakCount(),
                    view.coverage() == null ? null : view.coverage().breach(),
                    view.breaks().stream()
                            .map(broken -> new BreakResponse(
                                    broken.kind().name().toLowerCase(java.util.Locale.ROOT),
                                    broken.disposition().name().toLowerCase(java.util.Locale.ROOT),
                                    broken.railId(),
                                    broken.externalId(),
                                    broken.amount()))
                            .toList());
        }
    }

    public record BreakResponse(
            String kind,
            String disposition,
            String railId,
            String externalId,
            long amount) {
    }
}
