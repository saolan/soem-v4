package com.saolan.soem.compartido.config;

import java.io.IOException;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.container.PreMatching;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;

/**
 * CORS restringido unicamente al origen del frontend configurado en
 * {@code soem.cors.origen-permitido} (MicroProfile Config); nunca {@code "*"}
 * en producción, segun AGENTS.md. Responde el preflight {@code OPTIONS}
 * directamente y agrega los encabezados {@code Access-Control-*} a toda
 * respuesta de JAX-RS. Las que el servidor envia antes (el 401 de MP-JWT)
 * los reciben de {@link ExtensionCorsUndertow}.
 */
@Provider
@PreMatching
@Priority(Priorities.HEADER_DECORATOR)
public class FiltroCors implements ContainerRequestFilter, ContainerResponseFilter {

    @Inject
    @ConfigProperty(name = "soem.cors.origen-permitido")
    private String origenPermitido;

    @Override
    public void filter(ContainerRequestContext requestContext) throws IOException {
        if (HttpMethod.OPTIONS.equalsIgnoreCase(requestContext.getMethod())) {
            requestContext.abortWith(Response.ok().build());
        }
    }

    @Override
    public void filter(ContainerRequestContext requestContext, ContainerResponseContext responseContext) throws IOException {
        EncabezadosCors.para(origenPermitido).forEach(responseContext.getHeaders()::putSingle);
        // Evita que un proxy o cache intermedio reutilice la respuesta para otro origen.
        responseContext.getHeaders().add(EncabezadosCors.VARY, EncabezadosCors.ORIGIN);
    }
}
