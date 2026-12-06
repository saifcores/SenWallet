package sn.senwallet.payments.infrastructure.adapter.out.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import sn.senwallet.payments.application.port.out.IssuanceControl;

@Repository
public class JdbcIssuanceControl implements IssuanceControl {

    private final JdbcClient jdbc;

    public JdbcIssuanceControl(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean frozen() {
        return jdbc.sql("SELECT issuance_frozen FROM platform_controls")
                .query((rs, row) -> rs.getBoolean("issuance_frozen"))
                .single();
    }

    @Override
    public void setFrozen(boolean frozen) {
        jdbc.sql("""
                UPDATE platform_controls
                SET issuance_frozen = :frozen, updated_at = now()
                WHERE singleton
                """)
                .param("frozen", frozen)
                .update();
    }
}
