package com.demo.rag.service;

import com.demo.rag.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Carga 25 productos electrónicos ficticios (precios en ARS) en la tabla relacional
 * "productos" y genera sus embeddings en "producto_embeddings".
 */
@Service
public class ProductSeedService {

    private static final Logger log = LoggerFactory.getLogger(ProductSeedService.class);

    private record SeedProduct(String modelo, BigDecimal precio, int stock, String descripcionBreve) {
    }

    private static final List<SeedProduct> CATALOG = List.of(
            new SeedProduct("Mouse Logitech G502 Hero", new BigDecimal("72000"), 14, "Mouse gamer con cable, sensor óptico preciso y 11 botones programables para FPS y MOBA."),
            new SeedProduct("Mouse Razer DeathAdder Essential", new BigDecimal("48000"), 9, "Mouse gamer ergonómico para mano derecha, liviano y cómodo para sesiones largas."),
            new SeedProduct("Mouse Redragon Griffin M607", new BigDecimal("29500"), 3, "Mouse gamer económico con agarre ancho e iluminación lateral."),
            new SeedProduct("Mouse Logitech MX Master 3S", new BigDecimal("145000"), 6, "Mouse inalámbrico ergonómico de oficina y productividad con rueda electromagnética silenciosa."),
            new SeedProduct("Teclado HyperX Alloy Origins Core", new BigDecimal("132000"), 7, "Teclado mecánico gamer compacto sin pad numérico con switches lineales silenciosos."),
            new SeedProduct("Teclado Redragon Kumara K552", new BigDecimal("54000"), 18, "Teclado mecánico gamer compacto resistente, ideal para empezar a jugar en PC."),
            new SeedProduct("Teclado Logitech G213 Prodigy", new BigDecimal("68000"), 0, "Teclado gamer de membrana con reposamuñecas integrado resistente a salpicaduras."),
            new SeedProduct("Teclado Logitech K380 Bluetooth", new BigDecimal("49000"), 12, "Teclado inalámbrico compacto y liviano multidispositivo para tablet, notebook o PC."),
            new SeedProduct("Auriculares HyperX Cloud II", new BigDecimal("118000"), 8, "Auriculares gamer con micrófono desmontable, sonido envolvente y almohadillas cómodas."),
            new SeedProduct("Auriculares Logitech G733", new BigDecimal("185000"), 2, "Auriculares gamer inalámbricos ultralivianos con micrófono y batería de larga duración."),
            new SeedProduct("Auriculares Sony WH-CH520", new BigDecimal("79000"), 15, "Auriculares inalámbricos Bluetooth livianos para música, estudio y videollamadas."),
            new SeedProduct("Micrófono Fifine Ampligame A8", new BigDecimal("64000"), 11, "Micrófono USB condensador para streaming, podcasts y clases online con filtro antipop."),
            new SeedProduct("Webcam Logitech C920", new BigDecimal("109000"), 4, "Cámara web Full HD 1080p para videollamadas, streaming y reuniones de trabajo."),
            new SeedProduct("Monitor Samsung Odyssey G3 24\"", new BigDecimal("265000"), 5, "Monitor gamer de 24 pulgadas, 144Hz y base regulable en altura para juegos competitivos."),
            new SeedProduct("Monitor LG UltraGear 27\"", new BigDecimal("390000"), 3, "Monitor gamer IPS de 27 pulgadas con colores vivos y respuesta rápida de 1ms."),
            new SeedProduct("Monitor ASUS TUF VG249Q", new BigDecimal("315000"), 0, "Monitor gamer IPS antirreflejo de 24 pulgadas con parlantes integrados."),
            new SeedProduct("SSD Kingston NV2 1TB", new BigDecimal("86000"), 22, "Disco sólido interno NVMe rápido para acelerar el arranque del sistema y cargar juegos."),
            new SeedProduct("SSD Samsung 980 PRO 1TB", new BigDecimal("158000"), 6, "Unidad de almacenamiento NVMe de alto rendimiento para edición de video y consolas."),
            new SeedProduct("Disco Externo WD Elements 2TB", new BigDecimal("112000"), 10, "Disco rígido portátil USB para respaldos, fotos, documentos y archivos pesados."),
            new SeedProduct("RAM Corsair Vengeance RGB 16GB", new BigDecimal("78000"), 13, "Memoria RAM DDR4 de 16GB de alto rendimiento para PC gamer y multitarea."),
            new SeedProduct("RAM Kingston Fury Beast 16GB", new BigDecimal("62000"), 20, "Memoria RAM DDR4 de 16GB confiable de perfil bajo para cualquier gabinete."),
            new SeedProduct("Fuente Corsair CV650 650W", new BigDecimal("94000"), 7, "Fuente de alimentación 80 Plus Bronze de 650W silenciosa para PC de gama media."),
            new SeedProduct("Gabinete Cooler Master TD500 Mesh", new BigDecimal("142000"), 4, "Gabinete gamer con frente mallado de gran flujo de aire y panel de vidrio templado."),
            new SeedProduct("Router TP-Link Archer AX55", new BigDecimal("124000"), 9, "Router Wi-Fi 6 de doble banda para mayor velocidad y estabilidad en el hogar."),
            new SeedProduct("Estabilizador APC Back-UPS 600VA", new BigDecimal("136000"), 1, "Batería de respaldo UPS para proteger PC y router ante cortes de luz o bajones de tensión.")
    );

    private final ProductRepository productRepository;
    private final EmbeddingClient embeddingClient;

    public ProductSeedService(ProductRepository productRepository, EmbeddingClient embeddingClient) {
        this.productRepository = productRepository;
        this.embeddingClient = embeddingClient;
    }

    @Transactional
    public int seedCatalog() {
        for (SeedProduct item : CATALOG) {
            Long id = productRepository.upsertProduct(
                    item.modelo(),
                    item.precio(),
                    item.stock(),
                    item.descripcionBreve()
            );

            String textoIndexado = item.modelo() + " — " + item.descripcionBreve();
            float[] embedding = embeddingClient.embedDocument(textoIndexado);
            productRepository.saveEmbedding(id, textoIndexado, embedding);
        }

        log.info("Catálogo sembrado con {} productos electrónicos y sus embeddings.", CATALOG.size());
        return CATALOG.size();
    }
}
