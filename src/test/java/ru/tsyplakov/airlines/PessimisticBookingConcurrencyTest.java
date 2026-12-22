package ru.tsyplakov.airlines;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(
        classes = {AirlinesApplication.class, BookingConcurrencyContainers.class},
        properties = {
            "app.booking.strategy=PESSIMISTIC",
            "spring.datasource.hikari.maximum-pool-size=20",
            "spring.cache.type=redis"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PessimisticBookingConcurrencyTest extends BookingConcurrencyTest {}
