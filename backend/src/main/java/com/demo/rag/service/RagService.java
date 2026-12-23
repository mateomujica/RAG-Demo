package com.demo.rag.service;

import com.demo.rag.model.QueryResponse;
import com.demo.rag.model.RetrievedChunk;
import com.demo.rag.model.RetrievedProduct;
import com.demo.rag.repository.ChunkRepository;
import com.demo.rag.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Orquesta las 3 rutas del demo:
 * 1. SQL_DIRECT: consulta SQL parametrizada en Java (0 tokens).
 * 2. PRODUCTS_RAG: búsqueda semántica en producto_embeddings + Gemini (temperature 0.0).
 * 3. DOCUMENTS_RAG: búsqueda semántica en document_chunks + Gemini (temperature 0.0).
 */
@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private static final String NO_CONTEXT_MESSAGE =
            "No encontré información suficiente en el catálogo ni en las fichas cargadas para responder esta pregunta.";

    public enum QueryMode {
        AUTO, PRODUCTS, DOCUMENTS, TEXT_TO_SQL
    }

    private final EmbeddingClient embeddingClient;
    private final ChunkRepository chunkRepository;
    private final ProductRepository productRepository;
    private final ProductSqlRouterService sqlRouterService;
    private final TextToSqlService textToSqlService;
    private final LlmClient llmClient;
    private final int topK;
    private final double minSimilarity;

    public RagService(
            EmbeddingClient embeddingClient,
            ChunkRepository chunkRepository,
            ProductRepository productRepository,
            ProductSqlRouterService sqlRouterService,
            TextToSqlService textToSqlService,
            LlmClient llmClient,
            @Value("${rag.retrieval.top-k:3}") int topK,
            @Value("${rag.retrieval.min-similarity:0.50}") double minSimilarity
    ) {
        this.embeddingClient = embeddingClient;
        this.chunkRepository = chunkRepository;
        this.productRepository = productRepository;
        this.sqlRouterService = sqlRouterService;
        this.textToSqlService = textToSqlService;
        this.llmClient = llmClient;
        this.topK = topK;
        this.minSimilarity = minSimilarity;
    }

    public QueryResponse ask(String question, QueryMode mode) {
        // 0. Modo explícito Text-to-SQL libre (para probar SQL generado por Gemini)
        if (mode == QueryMode.TEXT_TO_SQL) {
            Optional<TextToSqlService.TextToSqlResult> llmSql = textToSqlService.execute(question);
            if (llmSql.isPresent()) {
                TextToSqlService.TextToSqlResult res = llmSql.get();
                return new QueryResponse(question, res.answer(), true, "TEXT_TO_SQL", res.sqlExecuted(), List.of(), List.of());
            }
            return new QueryResponse(
                    question,
                    "No se pudo traducir esta pregunta a una consulta SQL válida sobre la tabla productos.",
                    false,
                    "TEXT_TO_SQL",
                    null,
                    List.of(),
                    List.of()
            );
        }

        // 1. En AUTO o PRODUCTS intentamos primero el router SQL determinístico (0 tokens)
        if (mode == QueryMode.AUTO || mode == QueryMode.PRODUCTS) {
            Optional<ProductSqlRouterService.SqlRouteResult> sqlResult = sqlRouterService.tryResolve(question);
            if (sqlResult.isPresent()) {
                ProductSqlRouterService.SqlRouteResult res = sqlResult.get();
                return new QueryResponse(
                        question,
                        res.answer(),
                        true,
                        "SQL_DIRECT",
                        res.sqlExecuted(),
                        List.of(),
                        res.products()
                );
            }

            // 1b. Si no matcheó reglas fijas pero parece analítica/numérica, usamos Text-to-SQL libre
            if (textToSqlService.looksAnalytical(question)) {
                Optional<TextToSqlService.TextToSqlResult> llmSql = textToSqlService.execute(question);
                if (llmSql.isPresent()) {
                    TextToSqlService.TextToSqlResult res = llmSql.get();
                    return new QueryResponse(question, res.answer(), true, "TEXT_TO_SQL", res.sqlExecuted(), List.of(), List.of());
                }
            }
        }

        // 2. Si no aplicó SQL directo, vectorizamos la pregunta (1 llamada de embedding)
        float[] queryEmbedding = embeddingClient.embedQuery(question);

        if (mode == QueryMode.PRODUCTS) {
            return answerFromProductsVector(question, queryEmbedding);
        }
        if (mode == QueryMode.DOCUMENTS) {
            return answerFromDocumentsVector(question, queryEmbedding);
        }

        // 3. En modo AUTO: comparamos similitud contra Productos vs Documentos (fichas)
        List<RetrievedProduct> productCandidates = productRepository.findTopKSimilar(queryEmbedding, topK);
        List<RetrievedChunk> docCandidates = chunkRepository.findTopKSimilar(queryEmbedding, topK);

        double bestProductSim = productCandidates.stream()
                .mapToDouble(p -> p.similarity() != null ? p.similarity() : 0.0)
                .max()
                .orElse(0.0);
        double bestDocSim = docCandidates.stream()
                .mapToDouble(RetrievedChunk::similarity)
                .max()
                .orElse(0.0);

        log.info("AUTO routing -> bestProductSim={}, bestDocSim={}",
                String.format("%.4f", bestProductSim), String.format("%.4f", bestDocSim));

        if (bestDocSim >= minSimilarity && bestDocSim > bestProductSim) {
            return respondWithDocuments(question, docCandidates);
        }
        if (bestProductSim >= minSimilarity) {
            return respondWithProducts(question, productCandidates);
        }

        log.info("Ninguna fuente superó min-similarity={}. No se llama al LLM.", minSimilarity);
        return new QueryResponse(
                question,
                NO_CONTEXT_MESSAGE,
                false,
                "PRODUCTS_RAG",
                null,
                docCandidates,
                productCandidates
        );
    }

    private QueryResponse answerFromProductsVector(String question, float[] queryEmbedding) {
        List<RetrievedProduct> candidates = productRepository.findTopKSimilar(queryEmbedding, topK);
        for (RetrievedProduct p : candidates) {
            log.info("Producto candidato [{}] similarity={}", p.modelo(), String.format("%.4f", p.similarity()));
        }
        return respondWithProducts(question, candidates);
    }

    private QueryResponse respondWithProducts(String question, List<RetrievedProduct> candidates) {
        List<RetrievedProduct> relevant = candidates.stream()
                .filter(p -> p.similarity() != null && p.similarity() >= minSimilarity)
                .toList();

        if (relevant.isEmpty()) {
            return new QueryResponse(question, NO_CONTEXT_MESSAGE, false, "PRODUCTS_RAG", null, List.of(), candidates);
        }

        String prompt = buildProductsPrompt(question, relevant);
        String answer = llmClient.generate(prompt);
        return new QueryResponse(question, answer, true, "PRODUCTS_RAG", null, List.of(), relevant);
    }

    private QueryResponse answerFromDocumentsVector(String question, float[] queryEmbedding) {
        List<RetrievedChunk> candidates = chunkRepository.findTopKSimilar(queryEmbedding, topK);
        for (RetrievedChunk c : candidates) {
            log.info("Documento candidato [{}] similarity={}", c.citation(), String.format("%.4f", c.similarity()));
        }
        return respondWithDocuments(question, candidates);
    }

    private QueryResponse respondWithDocuments(String question, List<RetrievedChunk> candidates) {
        List<RetrievedChunk> relevant = candidates.stream()
                .filter(c -> c.similarity() >= minSimilarity)
                .toList();

        if (relevant.isEmpty()) {
            return new QueryResponse(question, NO_CONTEXT_MESSAGE, false, "DOCUMENTS_RAG", null, candidates, List.of());
        }

        String prompt = buildDocumentsPrompt(question, relevant);
        String answer = llmClient.generate(prompt);
        return new QueryResponse(question, answer, true, "DOCUMENTS_RAG", null, relevant, List.of());
    }

    private String buildProductsPrompt(String question, List<RetrievedProduct> products) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.of("es", "AR"));
        nf.setMaximumFractionDigits(0);

        StringBuilder contextBuilder = new StringBuilder();
        for (RetrievedProduct p : products) {
            contextBuilder
                    .append("- [ID #").append(p.id()).append("] ")
                    .append(p.modelo())
                    .append(" | Precio: $").append(nf.format(p.precio())).append(" ARS")
                    .append(" | Stock: ").append(p.stock())
                    .append(" | Descripción: ").append(p.descripcionBreve())
                    .append("\n");
        }

        return """
                Sos un asistente de una tienda de electrónica que responde preguntas ÚNICAMENTE usando el CATÁLOGO recuperado.

                Reglas estrictas:
                1. NO inventes modelos, precios, stock ni características que no estén en el catálogo.
                2. Si ninguno de los productos listados sirve para la consulta, respondé únicamente: "%s"
                3. Mencioná el modelo exacto, precio en ARS y stock disponible de cada producto recomendado.
                4. Respondé de forma clara, concisa y en español.

                CATÁLOGO RECUPERADO:
                %s
                PREGUNTA:
                %s
                """.formatted(NO_CONTEXT_MESSAGE, contextBuilder, question);
    }

    private String buildDocumentsPrompt(String question, List<RetrievedChunk> contextChunks) {
        StringBuilder contextBuilder = new StringBuilder();
        for (RetrievedChunk chunk : contextChunks) {
            contextBuilder
                    .append("--- Fragmento [")
                    .append(chunk.citation())
                    .append("] (título: ")
                    .append(chunk.titulo())
                    .append(") ---\n")
                    .append(chunk.content())
                    .append("\n\n");
        }

        return """
                Sos un asistente técnico básico que responde preguntas ÚNICAMENTE usando las FICHAS TÉCNICAS proporcionadas.

                Reglas estrictas:
                1. NO inventes, supongas ni agregues características que no estén explícitamente en las fichas.
                2. Si las fichas no contienen la respuesta, respondé únicamente: "%s"
                3. Respondé de forma clara, concisa y en español usando formato Markdown (viñetas y negritas cuando ayude).
                4. NO menciones nombres de archivos, IDs internos ni fragmentos de contexto.

                FICHAS TÉCNICAS:
                %s
                PREGUNTA:
                %s
                """.formatted(NO_CONTEXT_MESSAGE, contextBuilder, question);
    }
}
