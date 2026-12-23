package com.demo.rag.service;

import com.demo.rag.model.Product;
import com.demo.rag.model.RetrievedProduct;
import com.demo.rag.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Router determinístico SIN LLM (0 tokens):
 * Detecta preguntas estructuradas sobre la tabla "productos" (precios, stock, conteos, rankings)
 * y ejecuta directamente una consulta SQL parametrizada segura con JdbcTemplate.
 *
 * Si la pregunta es abierta, ambigua o semántica (ej. "necesito un mouse gamer"),
 * devuelve Optional.empty() para que siga hacia pgvector + Gemini.
 */
@Service
public class ProductSqlRouterService {

    private static final Logger log = LoggerFactory.getLogger(ProductSqlRouterService.class);

    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d+(?:[.,]\\d+)?)");

    public record SqlRouteResult(String answer, String sqlExecuted, List<RetrievedProduct> products) {
    }

    private final ProductRepository productRepository;

    public ProductSqlRouterService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public Optional<SqlRouteResult> tryResolve(String rawQuestion) {
        String q = normalize(rawQuestion);

        // Si el usuario pide explícitamente una recomendación abierta, dejamos que actúe pgvector + Gemini
        if (q.contains("recomenda") || q.contains("suger") || q.contains("cual me conviene")) {
            return Optional.empty();
        }

        // 1. Sin stock / agotados
        if (q.contains("sin stock") || q.contains("agotado") || q.contains("stock 0") || q.contains("stock igual a 0")) {
            List<Product> rows = productRepository.findOutOfStock();
            String sql = "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE stock = 0 ORDER BY modelo";
            return Optional.of(buildResult("Productos sin stock (stock = 0):", sql, rows));
        }

        // 2. Stock menor a N / poco stock
        if (q.contains("stock") && (q.contains("menor") || q.contains("menos de") || q.contains("inferior") || q.contains("debajo"))) {
            Integer limit = extractInt(q).orElse(5);
            List<Product> rows = productRepository.findStockBelow(limit);
            String sql = "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE stock < " + limit + " ORDER BY stock ASC, modelo";
            return Optional.of(buildResult("Productos con stock menor a " + limit + ":", sql, rows));
        }
        if (q.contains("poco stock") || q.contains("bajo stock")) {
            List<Product> rows = productRepository.findStockBelow(5);
            String sql = "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE stock < 5 ORDER BY stock ASC, modelo";
            return Optional.of(buildResult("Productos con bajo stock (menos de 5 unidades):", sql, rows));
        }

        // 3. Stock mayor a N
        if (q.contains("stock") && (q.contains("mayor") || q.contains("mas de") || q.contains("superior"))) {
            Optional<Integer> min = extractInt(q);
            if (min.isPresent()) {
                List<Product> rows = productRepository.findStockAbove(min.get());
                String sql = "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE stock > " + min.get() + " ORDER BY stock DESC, modelo";
                return Optional.of(buildResult("Productos con stock mayor a " + min.get() + ":", sql, rows));
            }
        }

        // 4. Precio menor/hasta N
        if ((q.contains("precio") || q.contains("cuest") || q.contains("sal") || q.contains("valor"))
                && (q.contains("menor") || q.contains("menos de") || q.contains("hasta") || q.contains("debajo"))) {
            Optional<BigDecimal> maxPrice = extractPrice(q);
            if (maxPrice.isPresent()) {
                List<Product> rows = productRepository.findPriceBelow(maxPrice.get());
                String sql = "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE precio <= " + maxPrice.get() + " ORDER BY precio ASC";
                return Optional.of(buildResult("Productos con precio hasta " + formatArs(maxPrice.get()) + ":", sql, rows));
            }
        }

        // 5. Precio mayor/desde N
        if ((q.contains("precio") || q.contains("cuest") || q.contains("sal") || q.contains("valor"))
                && (q.contains("mayor") || q.contains("mas de") || q.contains("desde") || q.contains("arriba"))) {
            Optional<BigDecimal> minPrice = extractPrice(q);
            if (minPrice.isPresent()) {
                List<Product> rows = productRepository.findPriceAbove(minPrice.get());
                String sql = "SELECT id, modelo, precio, stock, descripcion_breve FROM productos WHERE precio >= " + minPrice.get() + " ORDER BY precio ASC";
                return Optional.of(buildResult("Productos con precio desde " + formatArs(minPrice.get()) + ":", sql, rows));
            }
        }

        // 6. Más barato / más caro
        if (q.contains("mas barato") || q.contains("menor precio") || q.contains("mas economico")) {
            List<Product> rows = productRepository.findCheapest(3);
            String sql = "SELECT id, modelo, precio, stock, descripcion_breve FROM productos ORDER BY precio ASC LIMIT 3";
            return Optional.of(buildResult("Los 3 productos más baratos del catálogo:", sql, rows));
        }
        if (q.contains("mas caro") || q.contains("mayor precio")) {
            List<Product> rows = productRepository.findMostExpensive(3);
            String sql = "SELECT id, modelo, precio, stock, descripcion_breve FROM productos ORDER BY precio DESC LIMIT 3";
            return Optional.of(buildResult("Los 3 productos más caros del catálogo:", sql, rows));
        }

        // 7. Conteo total de productos
        if ((q.contains("cuantos") || q.contains("cantidad") || q.contains("total")) && q.contains("productos")) {
            int total = productRepository.countAll();
            String sql = "SELECT COUNT(*) FROM productos";
            log.info("Router SQL_DIRECT ejecutado (0 tokens): {}", sql);
            return Optional.of(new SqlRouteResult(
                    "Hay " + total + " productos cargados en el catálogo.",
                    sql,
                    List.of()
            ));
        }

        // 8. Listado completo
        if (q.contains("todos los productos") || q.contains("listar productos") || q.contains("mostrar catalogo") || q.contains("ver catalogo")) {
            List<Product> rows = productRepository.findAll();
            String sql = "SELECT id, modelo, precio, stock, descripcion_breve FROM productos ORDER BY id ASC";
            return Optional.of(buildResult("Catálogo completo (" + rows.size() + " productos):", sql, rows));
        }

        return Optional.empty();
    }

    private SqlRouteResult buildResult(String header, String sql, List<Product> rows) {
        log.info("Router SQL_DIRECT ejecutado (0 tokens): {}", sql);

        List<RetrievedProduct> retrieved = rows.stream()
                .map(p -> new RetrievedProduct(p.id(), p.modelo(), p.precio(), p.stock(), p.descripcionBreve(), null))
                .toList();

        if (rows.isEmpty()) {
            return new SqlRouteResult("No se encontraron productos que cumplan esa condición.", sql, retrieved);
        }

        StringBuilder sb = new StringBuilder(header).append("\n");
        for (Product p : rows) {
            sb.append("- ")
                    .append(p.modelo())
                    .append(" | Precio: ")
                    .append(formatArs(p.precio()))
                    .append(" | Stock: ")
                    .append(p.stock())
                    .append("\n");
        }
        return new SqlRouteResult(sb.toString().trim(), sql, retrieved);
    }

    private String normalize(String text) {
        String decomposed = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "").toLowerCase(Locale.ROOT).trim();
    }

    private Optional<Integer> extractInt(String q) {
        Matcher m = NUMBER_PATTERN.matcher(q);
        if (m.find()) {
            String raw = m.group(1).replace(".", "").replace(",", "");
            try {
                return Optional.of(Integer.parseInt(raw));
            } catch (NumberFormatException ignored) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private Optional<BigDecimal> extractPrice(String q) {
        Matcher m = NUMBER_PATTERN.matcher(q);
        if (m.find()) {
            String raw = m.group(1).replace(".", "").replace(",", "");
            try {
                return Optional.of(new BigDecimal(raw));
            } catch (NumberFormatException ignored) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private String formatArs(BigDecimal amount) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.of("es", "AR"));
        nf.setMaximumFractionDigits(0);
        return "$" + nf.format(amount) + " ARS";
    }
}
