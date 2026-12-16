package io.vacco.a4lb.cfg;

public class A4Tcp {

  public static final int DefaultMaxConnectionsPerIp = 512;
  public static final int DefaultTlsHandshakeTimeoutMs = 5000;
  public static final int DefaultMaxTlsHandshakes = 256;
  public static final int DefaultTlsReloadIntervalMs = 15000;

  public int maxConnectionsPerIp = DefaultMaxConnectionsPerIp;
  public int tlsHandshakeTimeoutMs = DefaultTlsHandshakeTimeoutMs;
  /** Listener-wide concurrent handshake limit; not per client IP. */
  public int maxTlsHandshakes = DefaultMaxTlsHandshakes;
  /** Poll interval for TLS certificate/key file changes. */
  public int tlsReloadIntervalMs = DefaultTlsReloadIntervalMs;

}
