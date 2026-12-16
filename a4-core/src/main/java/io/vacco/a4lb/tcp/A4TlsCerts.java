package io.vacco.a4lb.tcp;

import io.vacco.a4lb.cfg.A4Server;

import io.vacco.a4lb.cfg.A4Tls;

import javax.net.ssl.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

public class A4TlsCerts {

  public record Binding(String alias, A4Tls tls) {
  }

  public static List<Binding> bindingsOf(A4Server srv) {
    var bindings = new ArrayList<Binding>();
    for (var match : srv.match) {
      if (match.tls != null) {
        bindings.add(new Binding(match.matchLabel(), match.tls));
      }
    }
    if (srv.tls != null && srv.tls.base != null) {
      bindings.add(new Binding(A4TlsKeyManager.Base, srv.tls.base));
    }
    return bindings;
  }

  public static String fingerprint(File file) throws IOException {
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(Files.readAllBytes(file.toPath())));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is unavailable", e);
    }
  }

  public static SSLContext trustAllContext() {
    try {
      var sslContext = SSLContext.getInstance("TLS");
      sslContext.init(null, new TrustManager[]{
        new X509TrustManager() {
          public X509Certificate[] getAcceptedIssuers() {
            return null;
          }

          public void checkClientTrusted(X509Certificate[] certs, String authType) {
          }

          public void checkServerTrusted(X509Certificate[] certs, String authType) {
          }
        }
      }, new SecureRandom());
      return sslContext;
    } catch (Exception e) {
      throw new IllegalStateException("Unable to initialize all-trust SSL context", e);
    }
  }

  public static SSLContext forServer(A4Server srv) {
    try {
      var km = new A4TlsKeyManager();
      var sslContext = SSLContext.getInstance("TLS");
      for (var binding : bindingsOf(srv)) {
        km.add(binding.tls(), binding.alias());
      }
      sslContext.init(new KeyManager[]{km}, null, null);
      return sslContext;
    } catch (Exception e) {
      throw new IllegalStateException("Unable to initialize SSLContext", e);
    }
  }

  public static Optional<String> sniOf(SNIServerName sni) {
    if (!(sni instanceof SNIHostName)) {
      return Optional.empty();
    }
    return Optional.of(((SNIHostName) sni).getAsciiName());
  }

}
