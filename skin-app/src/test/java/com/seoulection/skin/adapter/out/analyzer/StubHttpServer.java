package com.seoulection.skin.adapter.out.analyzer;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/**
 * 외부 분석기(AILabTools·자체 모델) 테스트용 1회성 HTTP 서버.
 *
 * <p>두 분석기는 RestClient를 생성자에서 직접 만들어 {@code MockRestServiceServer}를 끼울 수 없다.
 * 그래서 JDK 내장 서버를 임의 포트에 띄워 <b>실제로 오간 multipart 본문</b>을 받아 두고, 정해 둔 응답을 돌려준다.
 * 새 의존성이 없다. 테스트마다 {@link #close()}로 내린다.
 */
public final class StubHttpServer implements AutoCloseable {

    private final HttpServer server;
    private volatile String lastRequestBody;

    private StubHttpServer(HttpServer server) {
        this.server = server;
    }

    /** 모든 경로에 {@code status}·{@code body}(JSON)로 답한다. */
    public static StubHttpServer respond(int status, String body) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        StubHttpServer stub = new StubHttpServer(server);
        server.createContext("/", exchange -> {
            stub.lastRequestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return stub;
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** 마지막 요청 본문(바이너리 포함이라 ISO-8859-1로 1:1 복원). 파트 이름 확인용. */
    public String lastRequestBody() {
        return lastRequestBody;
    }

    /** multipart 본문에 {@code name="..."} 파트가 있는가. */
    public boolean hasPart(String name) {
        return lastRequestBody != null && lastRequestBody.contains("name=\"" + name + "\"");
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
