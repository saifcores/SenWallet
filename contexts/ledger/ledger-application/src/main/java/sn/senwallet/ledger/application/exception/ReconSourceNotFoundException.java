package sn.senwallet.ledger.application.exception;

public final class ReconSourceNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ReconSourceNotFoundException(String reconSource) {
        super("no account tagged recon_source=" + reconSource);
    }
}
