package sn.senwallet.payments.application.port.out;

/** Set while a coverage breach is open. P2P is not affected. */
public interface IssuanceControl {

    boolean frozen();

    void setFrozen(boolean frozen);
}
