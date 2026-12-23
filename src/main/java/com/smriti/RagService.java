package com.smriti;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RagService {
    private static final int SIZE = 1000, OVERLAP = 200, TOP_K = 5;
    private final JdbcTemplate db;
    private final AiClient ai;
    private final ObjectMapper json;

    record Chunk(int page, String text) {}
    record Scored(Chunk chunk, double score) {}
    public record Answer(String answer, List<Integer> pages) {}

    public RagService(JdbcTemplate db, AiClient ai, ObjectMapper json) {
        this.db = db;
        this.ai = ai;
        this.json = json;
    }

    @Transactional
    public String ingest(byte[] pdf) throws IOException {
        List<Chunk> chunks = split(pdf);
        if (chunks.isEmpty()) throw new IllegalArgumentException("No text found in this PDF");
        String docId = UUID.randomUUID().toString();
        for (int i = 0; i < chunks.size(); i += 50) {
            List<Chunk> batch = chunks.subList(i, Math.min(i + 50, chunks.size()));
            List<double[]> vectors = ai.embed(batch.stream().map(Chunk::text).toList());
            for (int j = 0; j < batch.size(); j++) {
                db.update("INSERT INTO chunks(doc_id, page, content, embedding) VALUES (?,?,?,?)",
                        docId, batch.get(j).page(), batch.get(j).text(), write(vectors.get(j)));
            }
        }
        return docId;
    }

    private List<Chunk> split(byte[] pdf) throws IOException {
        List<Chunk> out = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            for (int p = 1; p <= doc.getNumberOfPages(); p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                String text = stripper.getText(doc).strip();
                for (int s = 0; s < text.length(); s += SIZE - OVERLAP) {
                    out.add(new Chunk(p, text.substring(s, Math.min(s + SIZE, text.length()))));
                    if (s + SIZE >= text.length()) break;
                }
            }
        }
        return out;
    }

    public Answer ask(String docId, String question) {
        double[] q = ai.embed(List.of(question)).get(0);
        List<Chunk> top = db.query("SELECT page, content, embedding FROM chunks WHERE doc_id = ?",
                        (rs, n) -> new Scored(new Chunk(rs.getInt("page"), rs.getString("content")),
                                cosine(q, read(rs.getString("embedding")))), docId)
                .stream()
                .sorted(Comparator.comparingDouble(Scored::score).reversed())
                .limit(TOP_K)
                .map(Scored::chunk)
                .toList();
        String answer = ai.chat("Answer only from the context and cite pages like [p. 3]. "
                        + "If the answer is not there, say you could not find it.",
                "Context:\n" + join(top) + "\nQuestion: " + question);
        return new Answer(answer, top.stream().map(Chunk::page).distinct().sorted().toList());
    }

    public String study(String docId, String type) {
        String task = switch (type) {
            case "quiz" -> "Write 5 multiple-choice questions with answers.";
            case "flashcards" -> "Write 10 flashcards as Q: and A: pairs.";
            default -> "Summarize the key points.";
        };
        // Uses the first 30 chunks to keep the prompt small
        List<Chunk> chunks = db.query("SELECT page, content FROM chunks WHERE doc_id = ? ORDER BY id LIMIT 30",
                (rs, n) -> new Chunk(rs.getInt("page"), rs.getString("content")), docId);
        return ai.chat(task + " Use only the given text.", join(chunks));
    }

    private static String join(List<Chunk> chunks) {
        return chunks.stream().map(c -> "[p. " + c.page() + "] " + c.text()).collect(Collectors.joining("\n\n"));
    }

    static double cosine(double[] a, double[] b) {
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        return dot / (Math.sqrt(na) * Math.sqrt(nb) + 1e-9);
    }

    private String write(double[] v) {
        try { return json.writeValueAsString(v); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    private double[] read(String s) {
        try { return json.readValue(s, double[].class); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }
}
