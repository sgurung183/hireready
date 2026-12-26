package com.hireready.hireready;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

// Stands in for Google's API. Answers in the order they were queued, and records what it was sent.
class FakeGemini {

    private record Answer(int status, String text, long delayMs) {
    }

    final List<String> requests = new CopyOnWriteArrayList<>();
    final List<String> paths = new CopyOnWriteArrayList<>();
    private final Queue<Answer> answers = new ConcurrentLinkedQueue<>();
    private final HttpServer server;

    FakeGemini() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.setExecutor(Executors.newCachedThreadPool(Thread.ofPlatform().daemon().factory()));
        server.createContext("/", exchange -> {
            paths.add(exchange.getRequestURI().getPath());
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Answer answer = answers.poll();
            if (answer == null) {
                answer = new Answer(500, "no answer queued", 0);
            }
            try {
                Thread.sleep(answer.delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] body = new ObjectMapper().writeValueAsBytes(Map.of("candidates", List.of(
                    Map.of("content", Map.of("role", "model", "parts", List.of(Map.of("text", answer.text)))))));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(answer.status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    void reset() {
        answers.clear();
        requests.clear();
        paths.clear();
    }

    void willRewriteAs(String optimizedText, double score, String... missing) {
        willRewriteSlowlyAs(optimizedText, score, 0, missing);
    }

    void willRewriteSlowlyAs(String optimizedText, double score, long delayMs, String... missing) {
        try {
            answers.add(new Answer(200, new ObjectMapper().writeValueAsString(Map.of(
                    "optimizedText", optimizedText, "matchScore", score, "missingRequirements", missing)), delayMs));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void willSay(String text) {
        answers.add(new Answer(200, text, 0));
    }

    void willFail() {
        answers.add(new Answer(500, "", 0));
    }
}
