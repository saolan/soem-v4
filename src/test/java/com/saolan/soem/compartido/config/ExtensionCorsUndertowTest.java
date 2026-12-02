package com.saolan.soem.compartido.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import io.undertow.server.HttpServerExchange;
import io.undertow.util.HeaderMap;
import io.undertow.util.HttpString;

/**
 * Tests unitarios de {@link ExtensionCorsUndertow}: el 401 que MP-JWT envia
 * antes de JAX-RS debe llevar los encabezados CORS, sin duplicar los que ya
 * puso {@link FiltroCors}.
 */
class ExtensionCorsUndertowTest {

    private static final String ORIGEN = "http://localhost:5173";

    @Test
    void completarEncabezados_deberiaAgregarlos_cuandoLaRespuestaNoLosTrae() {
        HttpServerExchange intercambio = new HttpServerExchange(null);
        intercambio.setStatusCode(401);

        ExtensionCorsUndertow.completarEncabezados(intercambio, ORIGEN);

        HeaderMap encabezados = intercambio.getResponseHeaders();
        assertEquals(ORIGEN, encabezados.getFirst("Access-Control-Allow-Origin"));
        assertEquals("true", encabezados.getFirst("Access-Control-Allow-Credentials"));
        assertEquals("GET, POST, PUT, DELETE, OPTIONS", encabezados.getFirst("Access-Control-Allow-Methods"));
        assertEquals("Authorization, Content-Type, Accept", encabezados.getFirst("Access-Control-Allow-Headers"));
        assertEquals("Origin", encabezados.getFirst("Vary"));
    }

    @Test
    void completarEncabezados_noDeberiaDuplicarLosQuePusoFiltroCors() {
        HttpServerExchange intercambio = new HttpServerExchange(null);
        HeaderMap encabezados = intercambio.getResponseHeaders();
        encabezados.put(HttpString.tryFromString("Access-Control-Allow-Origin"), ORIGEN);
        encabezados.put(HttpString.tryFromString("Vary"), "Origin");

        ExtensionCorsUndertow.completarEncabezados(intercambio, ORIGEN);

        assertEquals(1, encabezados.get("Access-Control-Allow-Origin").size());
        assertEquals(1, encabezados.get("Vary").size());
    }

    @Test
    void completarEncabezados_deberiaConservarElVaryExistente() {
        HttpServerExchange intercambio = new HttpServerExchange(null);
        intercambio.getResponseHeaders().put(HttpString.tryFromString("Vary"), "Accept-Encoding");

        ExtensionCorsUndertow.completarEncabezados(intercambio, ORIGEN);

        assertTrue(intercambio.getResponseHeaders().get("Vary").contains("Accept-Encoding"));
        assertTrue(intercambio.getResponseHeaders().get("Vary").contains("Origin"));
    }

    @Test
    void envolver_deberiaDelegarEnElSiguienteManejador_sinResolverElOrigenAntesDeConfirmar() throws Exception {
        AtomicBoolean delegado = new AtomicBoolean();
        AtomicBoolean origenResuelto = new AtomicBoolean();

        ExtensionCorsUndertow.envolver(intercambio -> delegado.set(true), () -> {
            origenResuelto.set(true);
            return ORIGEN;
        }).handleRequest(new HttpServerExchange(null));

        assertTrue(delegado.get());
        assertEquals(false, origenResuelto.get());
    }
}
