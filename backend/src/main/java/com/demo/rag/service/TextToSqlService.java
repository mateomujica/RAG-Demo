package com.demo.rag.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Text-to-SQL libre con Gemini + guardrails estrictos de solo lectura:
 * 1. Envía a Gemini (temperature 0.0) el esquema exacto de "productos".
 * 2. Valida que la salida sea únicamente un SELECT seguro sin comandos de escritura.
 * 3. Ejecuta dentro de una transacción readOnly y formatea la respuesta.
 */
@Service
public class TextToSqlService {

    private static final Logger log = LoggerFactory.getLogger(TextToSqlService.class);

    private static final Pattern FORBIDDEN_KEYWORDS = Pattern.compile(
            "\\b(INSERT|UPDATE|DELETE|DROP|ALTER|TRUNCATE|CREATE|GRANT|REVOKE|EXEC|EXECUTE|COPY|CALL|DO|SET|PG_SLEEP|PG_READ_FILE)\\b",
            Pattern.CASE_INSENSITIVE
    );

    public record TextToSqlResult(String answer, String sqlExecuted) {
    }

    private final LlmClient llmClient;
    private final JdbcTemplate jdbcTemplate;

    public TextToSqlService(LlmClient llmClient, JdbcTemplate jdbcTemplate) {
        this.llmClient = llmClient;
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Detecta si una pregunta que no matcheó reglas fijas parece analítica/numérica
     * (promedios, sumas, conteos, rankings o filtros por tabla).
     */
    public boolean looksAnalytical(String rawQuestion) {
        String decomposed = Normalizer.normalize(rawQuestion == null ? "" : rawQuestion, Normalizer.Form.NFD);
        String q = decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "").toLowerCase(Locale.ROOT);

        return q.contains("promedio")
                || q.contains("suma")
                || q.contains("total")
                || q.contains("inventario")
                || q.contains("valor")
                || q.contains("cuantos")
                || q.contains("cuantas")
                || q.contains("cantidad")
                || q.contains("stock")
                || q.contains("precio")
                || q.contains("entre ")
                || q.contains("ordenad")
                || q.contains("top ");
    }

    @Transactional(readOnly = true)
    public Optional<TextToSqlResult> execute(String question) {
        String prompt = buildSqlPrompt(question);
        String rawModelOutput = llmClient.generate(prompt);
        String sql = sanitizeModelSql(rawModelOutput);

        if (sql.equalsIgnoreCase("NO_SQL")) {
            log.info("Text-to-SQL determinó que la pregunta no es resoluble por SQL: {}", question);
            return Optional.empty();
        }

        try {
            validateReadOnlySql(sql);
        } catch (IllegalArgumentException ex) {
            log.warn("SQL generado bloqueado por guardrail: {} | SQL={}", ex.getMessage(), sql);
            return Optional.empty();
        }

        try {
            log.info("Ejecutando Text-to-SQL validado: {}", sql);
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);
            String formatted = formatRows(rows);
            return Optional.of(new TextToSqlResult(formatted, sql));
        } catch (Exception ex) {
            log.warn("Error al ejecutar SQL generado por LLM: {} | SQL={}", ex.getMessage(), sql);
            return Optional.empty();
        }
    }

    private String buildSqlPrompt(String question) {
        return """
                Sos un experto en PostgreSQL. Tu única tarea es traducir la pregunta del usuario a UNA consulta SQL SELECT válida.

                Esquema disponible:
                TABLE productos (
                    id BIGSERIAL PRIMARY KEY,
                    modelo VARCHAR(120) NOT NULL,
                    precio NUMERIC(12, 2) NOT NULL,
                    stock INT NOT NULL,
                    descripcion_breve TEXT NOT NULL
                );

                Reglas estrictas:
                1. Devolvé ÚNICAMENTE la consulta SQL SELECT (sin bloques ```sql, sin explicaciones, sin punto y coma final).
                2. Usá únicamente la tabla "productos" y sus columnas exactas.
                3. Para filtrar por tipo o categoría (ej. mouse, teclado, monitor, auriculares, ssd, ram), usá ILIKE sobre "modelo" o "descripcion_breve".
                4. Agregá LIMIT 25 si no es una función de agregación (COUNT, SUM, AVG, MIN, MAX).
                5. Si la pregunta es subjetiva/abierta (ej. recomendación sin criterio numérico) o pide datos que no existen en la tabla (ej. color, switches, RGB), respondé exactamente: NO_SQL

                PREGUNTA:
                %s
                """.formatted(question);
    }

    private String sanitizeModelSql(String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = raw.trim();
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.replaceFirst("^```(?:sql)?\\s*", "");
            cleaned = cleaned.replaceFirst("\\s*```$", "");
        }
        cleaned = cleaned.trim();
        if (cleaned.endsWith(";")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
        }
        return cleaned;
    }

    private void validateReadOnlySql(String sql) {
        if (sql.isBlank()) {
            throw new IllegalArgumentException("SQL vacío");
        }
        String upper = sql.toUpperCase(Locale.ROOT);
        if (!upper.startsWith("SELECT ") && !upper.startsWith("SELECT\n")) {
            throw new IllegalArgumentException("Solo se permiten consultas SELECT");
        }
        if (sql.contains(";") || sql.contains("--") || sql.contains("/*")) {
            throw new IllegalArgumentException("Caracteres de comentario o múltiples sentencias no permitidos");
        }
        if (FORBIDDEN_KEYWORDS.matcher(sql).find()) {
            throw new IllegalArgumentException("Palabra clave prohibida detectada en SQL");
        }
    }

    private String formatRows(List<Map<String, Object>> rows) {
        if (rows.isEmpty()) {
            return "La consulta SQL no devolvió resultados.";
        }

        // Caso típico de agregación (ej. 1 fila, 1 columna: SUM, COUNT, AVG)
        if (rows.size() == 1 && rows.get(0).size() == 1) {
            Map.Entry<String, Object> entry = rows.get(0).entrySet().iterator().next();
            return entry.getKey() + ": " + formatValue(entry.getKey(), entry.getValue());
        }

        StringBuilder sb = new StringBuilder("Resultados obtenidos por SQL (" + rows.size() + " fila(s)):\n");
        int limit = Math.min(rows.size(), 25);
        for (int i = 0; i < limit; i++) {
            Map<String, Object> row = rows.get(i);
            sb.append("- ");
            int colIdx = 0;
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                if (colIdx > 0) {
                    sb.append(" | ");
                }
                sb.append(entry.getKey()).append(": ").append(formatValue(entry.getKey(), entry.getValue()));
                colIdx++;
            }
            sb.append("\n");
        }
        return sb.toString().trim();
    }

    private String formatValue(String columnName, Object value) {
        if (value == null) {
            return "0";
        }
        if (value instanceof BigDecimal bd) {
            String col = columnName.toLowerCase(Locale.ROOT);
            NumberFormat nf = NumberFormat.getNumberInstance(Locale.of("es", "AR"));
            nf.setMaximumFractionDigits(2);
            if (col.contains("precio") || col.contains("valor") || col.contains("total") || col.contains("promedio") || col.contains("sum") || col.contains("avg")) {
                return "$" + nf.format(bd) + " ARS";
            }
            return nf.format(bd);
        }
        return value.toString();
    }
}
