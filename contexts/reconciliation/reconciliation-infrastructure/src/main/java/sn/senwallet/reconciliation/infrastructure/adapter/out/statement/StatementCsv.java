package sn.senwallet.reconciliation.infrastructure.adapter.out.statement;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import sn.senwallet.reconciliation.domain.model.Lines.ExternalLine;

/** Bank statement CSV: {@code reference,amount,currency,description,created_at}. */
final class StatementCsv {

    private StatementCsv() {
    }

    static List<ExternalLine> parse(String csv) {
        var lines = new ArrayList<ExternalLine>();
        var rows = csv.split("\\R");
        for (var i = 1; i < rows.length; i++) {
            if (rows[i].isBlank()) {
                continue;
            }
            var fields = split(rows[i]);
            if (fields.size() < 5) {
                throw new IllegalArgumentException("statement row " + i + " has " + fields.size() + " columns");
            }
            lines.add(new ExternalLine(
                    fields.get(0),
                    Long.parseLong(fields.get(1)),
                    null,
                    Instant.parse(fields.get(4))));
        }
        return lines;
    }

    private static List<String> split(String row) {
        var fields = new ArrayList<String>();
        var current = new StringBuilder();
        var quoted = false;
        for (var i = 0; i < row.length(); i++) {
            var ch = row.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < row.length() && row.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (ch == ',' && !quoted) {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        fields.add(current.toString());
        return fields;
    }
}
