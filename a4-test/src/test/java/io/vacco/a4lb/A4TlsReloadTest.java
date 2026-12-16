package io.vacco.a4lb;

import com.google.gson.Gson;
import io.vacco.a4lb.cfg.*;
import io.vacco.a4lb.impl.A4Lb;
import io.vacco.a4lb.tcp.A4TlsCerts;
import j8spec.annotation.DefinedOrder;
import j8spec.junit.J8SpecRunner;
import org.junit.runner.RunWith;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.function.BooleanSupplier;

import static j8spec.J8Spec.it;
import static org.junit.Assert.*;

@DefinedOrder
@RunWith(J8SpecRunner.class)
public class A4TlsReloadTest {

  private static final Path Certs = Path.of("./src/test/resources/certs");

  private static int freeTcpPort() throws Exception {
    try (var socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
      return socket.getLocalPort();
    }
  }

  private static A4Config tlsConfig(int proxyPort, int backendPort, Path certPath, Path keyPath) {
    var tcp = new A4Tcp();
    tcp.tlsReloadIntervalMs = 50;

    var server = new A4Server()
      .id("tls-reload")
      .addr(new A4Sock().host("127.0.0.1").port(proxyPort))
      .match(new A4Match().pool(new A4Pool().hosts(
        new A4Backend().addr(new A4Sock().host("127.0.0.1").port(backendPort)).state(A4BackendState.Up)
      )));
    server.tcp = tcp;

    var tls = new A4ServerTls();
    tls.base = new A4Tls();
    tls.base.certPath = certPath.toString();
    tls.base.keyPath = keyPath.toString();
    server.tls = tls;

    return new A4Config()
      .id("tls-reload")
      .description("TLS reload")
      .server(server);
  }

  private static SSLSocket connect(int port) throws Exception {
    var client = (SSLSocket) A4TlsCerts.trustAllContext().getSocketFactory()
      .createSocket("127.0.0.1", port);
    var params = client.getSSLParameters();
    params.setServerNames(List.of(new SNIHostName("test.localhost")));
    client.setSSLParameters(params);
    client.setSoTimeout(3000);
    client.startHandshake();
    return client;
  }

  private static String peerSubject(SSLSocket socket) throws Exception {
    var cert = (X509Certificate) socket.getSession().getPeerCertificates()[0];
    return cert.getSubjectX500Principal().getName();
  }

  private static void await(String message, BooleanSupplier condition) throws Exception {
    var deadline = System.currentTimeMillis() + 3000;
    while (System.currentTimeMillis() < deadline) {
      if (condition.getAsBoolean()) {
        return;
      }
      Thread.sleep(25);
    }
    fail(message);
  }

  private static String peerSubjectOrNull(int port) {
    try (var probe = connect(port)) {
      return peerSubject(probe);
    } catch (Exception e) {
      return null;
    }
  }

  private static void echo(String payload, SSLSocket client) throws Exception {
    var bytes = payload.getBytes(StandardCharsets.UTF_8);
    client.getOutputStream().write(bytes);
    client.getOutputStream().flush();
    assertEquals(payload, new String(client.getInputStream().readNBytes(bytes.length), StandardCharsets.UTF_8));
  }

  static {
    it("Reloads a certificate/key pair while preserving established sessions", () -> {
      var backend = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
      var echoThread = Thread.ofVirtual().name("a4-tls-echo").start(() -> {
        try (var socket = backend.accept()) {
          var buffer = new byte[128];
          int read;
          while ((read = socket.getInputStream().read(buffer)) > 0) {
            socket.getOutputStream().write(buffer, 0, read);
            socket.getOutputStream().flush();
          }
        } catch (Exception e) {
          // test teardown
        }
      });

      var dir = Files.createTempDirectory("a4-tls-reload");
      var certPath = dir.resolve("cert.pem");
      var keyPath = dir.resolve("key.key");
      Files.copy(Certs.resolve("awe4lb.pem"), certPath);
      Files.copy(Certs.resolve("awe4lb.key"), keyPath);

      var proxyPort = freeTcpPort();
      var cfg = tlsConfig(proxyPort, backend.getLocalPort(), certPath, keyPath);
      var lb = new A4Lb(cfg, new Gson());
      SSLSocket established = null;
      try {
        lb.open();
        established = connect(proxyPort);
        assertTrue(peerSubject(established).contains("CN=momo.localhost"));
        echo("hello", established);

        Files.copy(Certs.resolve("awe4lb-alt.pem"), certPath, StandardCopyOption.REPLACE_EXISTING);
        Thread.sleep(250);
        var stillOld = peerSubjectOrNull(proxyPort);
        assertNotNull(stillOld);
        assertTrue(stillOld.contains("CN=momo.localhost"));

        Files.copy(Certs.resolve("awe4lb-alt.key"), keyPath, StandardCopyOption.REPLACE_EXISTING);
        await("new certificate was not served", () -> {
          var subject = peerSubjectOrNull(proxyPort);
          return subject != null && subject.contains("CN=alt.localhost");
        });

        echo("again", established);
      } finally {
        if (established != null) {
          established.close();
        }
        lb.close();
        backend.close();
        echoThread.join(1000);
        Files.deleteIfExists(certPath);
        Files.deleteIfExists(keyPath);
        Files.deleteIfExists(dir);
      }
    });

    it("Reloads when only the certificate changes with the same private key", () -> {
      var dir = Files.createTempDirectory("a4-tls-cert-only");
      var certPath = dir.resolve("cert.pem");
      var keyPath = dir.resolve("key.key");
      Files.copy(Certs.resolve("awe4lb.pem"), certPath);
      Files.copy(Certs.resolve("awe4lb.key"), keyPath);

      var proxyPort = freeTcpPort();
      var cfg = tlsConfig(proxyPort, 1, certPath, keyPath);
      var lb = new A4Lb(cfg, new Gson());
      try {
        lb.open();
        var initialSubject = peerSubjectOrNull(proxyPort);
        assertNotNull(initialSubject);
        assertTrue(initialSubject.contains("CN=momo.localhost"));

        Files.copy(Certs.resolve("awe4lb-renewed.pem"), certPath, StandardCopyOption.REPLACE_EXISTING);
        await("renewed certificate was not served", () -> {
          var subject = peerSubjectOrNull(proxyPort);
          return subject != null && subject.contains("CN=renewed.localhost");
        });
      } finally {
        lb.close();
        Files.deleteIfExists(certPath);
        Files.deleteIfExists(keyPath);
        Files.deleteIfExists(dir);
      }
    });
  }
}
