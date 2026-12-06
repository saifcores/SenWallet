package sn.senwallet.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;

/**
 * Reserves host ports by holding {@link ServerSocket}s open until the caller
 * releases them. A bare {@code new ServerSocket(0).getLocalPort()} closes the
 * socket immediately and races other tests or Testcontainers on the same JVM.
 */
public final class FreePorts implements AutoCloseable {

    private final List<ServerSocket> sockets = new ArrayList<>();

    public int reserve() {
        try {
            var socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
            socket.setReuseAddress(true);
            sockets.add(socket);
            return socket.getLocalPort();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** Closes every reserved socket so the ports can be bound by Spring. */
    public void releaseAll() {
        for (var socket : sockets) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // The next bind will surface a real conflict.
            }
        }
        sockets.clear();
    }

    @Override
    public void close() {
        releaseAll();
    }
}
