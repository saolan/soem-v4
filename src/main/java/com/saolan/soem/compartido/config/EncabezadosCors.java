package com.saolan.soem.compartido.config;

import java.util.Map;

/**
 * Encabezados CORS de la API, compartidos por {@link FiltroCors} (respuestas
 * de JAX-RS) y {@link ExtensionCorsUndertow} (respuestas que el servidor
 * envia antes de JAX-RS, como el 401 de MP-JWT). Un solo lugar evita que
 * ambas rutas respondan con politicas distintas.
 */
final class EncabezadosCors {

    static final String PERMITIR_ORIGEN = "Access-Control-Allow-Origin";
    static final String VARY = "Vary";
    static final String ORIGIN = "Origin";

    private static final String METODOS_PERMITIDOS = "GET, POST, PUT, DELETE, OPTIONS";
    private static final String ENCABEZADOS_PERMITIDOS = "Authorization, Content-Type, Accept";

    private EncabezadosCors() {
    }

    /**
     * Encabezados de valor unico para el origen permitido. {@code Vary} no se
     * incluye: se agrega aparte, sin reemplazar los valores que ya tenga.
     */
    static Map<String, String> para(String origenPermitido) {
        return Map.of(
                PERMITIR_ORIGEN, origenPermitido,
                "Access-Control-Allow-Methods", METODOS_PERMITIDOS,
                "Access-Control-Allow-Headers", ENCABEZADOS_PERMITIDOS,
                "Access-Control-Allow-Credentials", "true");
    }
}
