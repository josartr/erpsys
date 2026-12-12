package cl.minimarket.pos.inventory.config;

import cl.minimarket.pos.inventory.model.Product;
import cl.minimarket.pos.inventory.model.ProductBarcode;
import cl.minimarket.pos.inventory.model.UnitType;
import cl.minimarket.pos.inventory.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.datafaker.Faker;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

@Slf4j
@Component
@Profile("dev")
@RequiredArgsConstructor
public class DataLoader implements CommandLineRunner {

    private final ProductRepository productRepository;

    @Override
    public void run(String... args) {
        if (productRepository.count() > 2) {
            log.info("DataLoader omitido: ya existen {} productos en la base de datos", productRepository.count());
            return;
        }

        Faker faker = new Faker(Locale.of("es", "CL"));
        int created = 0;

        for (int i = 1; i <= 15; i++) {
            String sku = String.format("DEV-PROD-%03d", i);
            if (productRepository.existsBySku(sku)) {
                continue;
            }

            boolean isWeight = i % 5 == 0;
            BigDecimal cost = BigDecimal.valueOf(faker.number().numberBetween(300, 3500))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal sale = cost.multiply(BigDecimal.valueOf(1.35))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal stock = BigDecimal.valueOf(faker.number().numberBetween(2, 80))
                    .setScale(3, RoundingMode.HALF_UP);
            BigDecimal minStock = BigDecimal.valueOf(faker.number().numberBetween(5, 15))
                    .setScale(3, RoundingMode.HALF_UP);

            Product product = new Product();
            product.setSku(sku);
            product.setPluCode(isWeight ? String.valueOf(200 + i) : null);
            product.setName(faker.commerce().productName());
            product.setDescription("Producto de prueba generado en perfil dev");
            product.setUnitType(isWeight ? UnitType.WEIGHT : UnitType.UNIT);
            product.setCostPrice(cost);
            product.setSalePrice(sale);
            product.setStockQuantity(stock);
            product.setMinStock(minStock);
            product.setIsActive(Boolean.TRUE);

            if (!isWeight) {
                ProductBarcode barcode = new ProductBarcode();
                barcode.setBarcode(String.format("780999000%04d", i));
                barcode.setPackName("Unidad");
                barcode.setConversionFactor(BigDecimal.ONE.setScale(3, RoundingMode.UNNECESSARY));
                barcode.setIsPrimary(Boolean.TRUE);
                product.addBarcode(barcode);
            }

            productRepository.save(product);
            created++;
        }

        log.info("DataLoader (perfil dev) generó {} productos de muestra", created);
    }
}
