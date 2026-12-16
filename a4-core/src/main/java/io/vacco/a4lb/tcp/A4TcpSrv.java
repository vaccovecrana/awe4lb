package io.vacco.a4lb.tcp;

import io.vacco.a4lb.cfg.A4Server;
import io.vacco.a4lb.cfg.A4StatsServer;
import io.vacco.a4lb.cfg.A4Tcp;
import io.vacco.a4lb.impl.A4Srv;
import io.vacco.a4lb.sel.A4Selector;
import io.vacco.a4lb.util.A4Io;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import static io.vacco.a4lb.util.A4Logging.onError;
import static io.vacco.a4lb.util.A4Logging.rootCauseOf;

public class A4TcpSrv implements A4Srv {

  public static final Logger log = LoggerFactory.getLogger(A4TcpSrv.class);
  private static final int Backlog = 4096;

  private record TlsFingerprint(String certSha256, String keySha256) {
  }

  private final ServerSocket serverSocket;
  private final A4Server srvConfig;
  private final A4Selector bkSel;
  private final A4TcpSessions sessions;
  private final boolean tlsEnabled;
  private final AtomicBoolean tlsReloading = new AtomicBoolean();

  private volatile SSLContext tlsContext;
  private volatile Map<String, TlsFingerprint> activeTlsFingerprints = Map.of();
  private volatile String lastTlsReloadError;
  private volatile boolean closed;

  public A4TcpSrv(A4Server srv, A4Selector bkSel) {
    try {
      this.srvConfig = Objects.requireNonNull(srv);
      this.bkSel = Objects.requireNonNull(bkSel);
      this.sessions = new A4TcpSessions(srv.id, srv.tcp != null ? srv.tcp : new A4Tcp());
      this.tlsEnabled = srvConfig.tls != null;
      if (tlsEnabled) {
        log.info("{} - initializing SSL context", srv.id);
        this.tlsContext = A4TlsCerts.forServer(srv);
        try {
          this.activeTlsFingerprints = readTlsFingerprints();
        } catch (IOException ioe) {
          throw new IllegalStateException("Unable to fingerprint TLS certificate files", ioe);
        }
      }
      var addr = new InetSocketAddress(srv.addr.host, srv.addr.port);
      var plainSocket = new ServerSocket();
      plainSocket.setReuseAddress(true);
      plainSocket.bind(addr, Backlog);
      this.serverSocket = plainSocket;
      log.info("{} - {} - TCP ingress open", srv.id, serverSocket.getLocalSocketAddress());
    } catch (IOException ioe) {
      onError(log, "Unable to open server socket {}", ioe, srv.addr);
      throw new IllegalStateException(ioe);
    }
  }

  private Map<String, TlsFingerprint> readTlsFingerprints() throws IOException {
    var fingerprints = new LinkedHashMap<String, TlsFingerprint>();
    for (var binding : A4TlsCerts.bindingsOf(srvConfig)) {
      var tls = binding.tls();
      fingerprints.put(binding.alias(), new TlsFingerprint(
        A4TlsCerts.fingerprint(new File(tls.certPath)),
        A4TlsCerts.fingerprint(new File(tls.keyPath))
      ));
    }
    return Collections.unmodifiableMap(fingerprints);
  }

  private void logTlsReloadFailure(Exception e) {
    var cause = rootCauseOf(e);
    var errorKey = cause.getClass().getName() + ":" + String.valueOf(cause.getMessage());
    if (!errorKey.equals(lastTlsReloadError)) {
      lastTlsReloadError = errorKey;
      onError(log, "{} - Unable to reload TLS certificates, keeping current context",
        e, srvConfig.id);
    }
  }

  public boolean reloadTlsIfChanged() {
    if (!tlsEnabled || closed || !tlsReloading.compareAndSet(false, true)) {
      return false;
    }
    try {
      Map<String, TlsFingerprint> before;
      try {
        before = readTlsFingerprints();
      } catch (Exception e) {
        logTlsReloadFailure(e);
        return false;
      }
      if (before.equals(activeTlsFingerprints)) {
        lastTlsReloadError = null;
        return false;
      }
      try {
        var candidate = A4TlsCerts.forServer(srvConfig);
        var after = readTlsFingerprints();
        if (!before.equals(after)) {
          if (log.isDebugEnabled()) {
            log.debug("{} - TLS files changed during reload, retrying on next poll", srvConfig.id);
          }
          return false;
        }
        tlsContext = candidate;
        activeTlsFingerprints = after;
        lastTlsReloadError = null;
        log.info("{} - reloaded TLS certificates", srvConfig.id);
        return true;
      } catch (Exception e) {
        logTlsReloadFailure(e);
        return false;
      }
    } finally {
      tlsReloading.set(false);
    }
  }

  private SSLSocket wrapTls(Socket socket) throws IOException {
    var context = tlsContext;
    if (context == null) {
      throw new IllegalStateException("TLS context is not initialized");
    }
    var sslSocket = (SSLSocket) context.getSocketFactory().createSocket(
      socket, socket.getInetAddress().getHostAddress(), socket.getPort(), true
    );
    sslSocket.setUseClientMode(false);
    sslSocket.setNeedClientAuth(false);
    sslSocket.setEnabledProtocols(
      srvConfig.tls.protocols != null ? srvConfig.tls.protocols : sslSocket.getSupportedProtocols()
    );
    sslSocket.setEnabledCipherSuites(
      srvConfig.tls.ciphers != null ? srvConfig.tls.ciphers : sslSocket.getSupportedCipherSuites()
    );
    return sslSocket;
  }

  @Override
  public Void call() {
    while (!serverSocket.isClosed()) {
      Socket clientSocket;
      try {
        clientSocket = serverSocket.accept();
      } catch (Exception e) {
        if (serverSocket.isClosed()) {
          break;
        }
        onError(log, "{} - Unable to accept tcp connection", e, serverSocket.getLocalSocketAddress());
        try {
          // Back off briefly on transient accept() failures; avoid a tight spin.
          Thread.sleep(50);
        } catch (InterruptedException ie) {
          Thread.currentThread().interrupt();
          break;
        }
        continue;
      }
      if (tlsEnabled) {
        try {
          clientSocket = wrapTls(clientSocket);
        } catch (Exception e) {
          onError(log, "{} - Unable to initialize TLS session", e, srvConfig.id);
          A4Io.close(clientSocket);
          continue;
        }
      }
      var sess = sessions.open(bkSel, clientSocket, tlsEnabled);
      if (sess != null) {
        sess.start();
      }
    }
    return null;
  }

  @Override
  public void close() {
    closed = true;
    A4Io.close(serverSocket);
    int sessCount = sessions.closeAll();
    log.info(
      "{} - {} - TCP ingress closed{}",
      srvConfig.id, serverSocket.getLocalSocketAddress(),
      sessCount > 0 ? " (" + sessCount + " sessions)" : ""
    );
  }

  public A4StatsServer stats() {
    var stats = sessions.stats();
    stats.serverType = tlsEnabled ? "TLS" : "TCP";
    return stats;
  }

}
