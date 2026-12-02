package com.saolan.soem.compartido.config;

import java.util.Map;
import java.util.function.Supplier;

import org.eclipse.microprofile.config.ConfigProvider;

import io.undertow.server.HttpHandler;
import io.undertow.server.HttpServerExchange;
import io.undertow.servlet.ServletExtension;
import io.undertow.servlet.api.DeploymentInfo;
import io.undertow.util.HeaderMap;
import io.undertow.util.HttpString;
import jakarta.servlet.ServletContext;

/**
 * Agrega los encabezados CORS a las respuestas que no pasan por JAX-RS.
 * <p>
 * Ante un Bearer invalido o vencido, el mecanismo MP-JWT de WildFly responde
 * 401 en la cadena de seguridad de Undertow, antes de los filtros de servlet
 * y de JAX-RS: {@link FiltroCors} nunca se ejecuta y el navegador oculta ese
 * 401 al frontend como error de CORS, que entonces no sabe que debe renovar
 * la sesion. Este envoltorio externo se ejecuta antes que la seguridad y
 * completa los encabezados al confirmar la respuesta, solo si faltan, para
 * no duplicar los que ya puso {@link FiltroCors} (un
 * {@code Access-Control-Allow-Origin} repetido tambien lo rechaza el navegador).
 * <p>
 * Se registra con {@code META-INF/services/io.undertow.servlet.ServletExtension}.
 * Es API de Undertow, el servidor web de WildFly: no hay un punto estandar de
 * Jakarta EE anterior a la autenticacion.
 */
public class ExtensionCorsUndertow implements ServletExtension {

    static final String PROPIEDAD_ORIGEN = "soem.cors.origen-permitido";

    @Override
    public void handleDeployment(DeploymentInfo deploymentInfo, ServletContext servletContext) {
        ClassLoader cargador = deploymentInfo.getClassLoader();
        // Se lee en la primera solicitud: durante el despliegue la configuracion puede no estar lista.
        Supplier<String> origen = new OrigenPerezoso(() ->
                ConfigProvider.getConfig(cargador).getValue(PROPIEDAD_ORIGEN, String.class));
        deploymentInfo.addOuterHandlerChainWrapper(siguiente -> envolver(siguiente, origen));
    }

    static HttpHandler envolver(HttpHandler siguiente, Supplier<String> origen) {
        return intercambio -> {
            intercambio.addResponseCommitListener(confirmado -> completarEncabezados(confirmado, origen.get()));
            siguiente.handleRequest(intercambio);
        };
    }

    /** Agrega los encabezados CORS si la respuesta no los trae. */
    static void completarEncabezados(HttpServerExchange intercambio, String origenPermitido) {
        HeaderMap encabezados = intercambio.getResponseHeaders();
        if (encabezados.contains(EncabezadosCors.PERMITIR_ORIGEN)) {
            return;
        }
        for (Map.Entry<String, String> encabezado : EncabezadosCors.para(origenPermitido).entrySet()) {
            encabezados.put(HttpString.tryFromString(encabezado.getKey()), encabezado.getValue());
        }
        encabezados.add(HttpString.tryFromString(EncabezadosCors.VARY), EncabezadosCors.ORIGIN);
    }

    /** Resuelve el origen una sola vez, en la primera solicitud. */
    private static final class OrigenPerezoso implements Supplier<String> {

        private final Supplier<String> fuente;
        private volatile String valor;

        private OrigenPerezoso(Supplier<String> fuente) {
            this.fuente = fuente;
        }

        @Override
        public String get() {
            String actual = valor;
            if (actual == null) {
                actual = fuente.get();
                valor = actual;
            }
            return actual;
        }
    }
}
